import { createServer, type IncomingMessage, type ServerResponse } from "http";
import { type Socket } from "net";
import { WebSocketServer, type WebSocket } from "ws";

type SocketRole = "host" | "client";

type SignalMessage = {
  type: string;
  roomId?: string;
  clientId?: string;
  sdpType?: string;
  sdp?: string;
  sdpMid?: string;
  sdpMLineIndex?: number;
  candidate?: string;
  sender?: string;
  text?: string;
  reason?: string;
};

type RoomState = {
  host?: WebSocket;
  clients: Map<string, WebSocket>;
};

type ConnectionState = {
  role?: SocketRole;
  roomId?: string;
  clientId?: string;
  closed?: boolean;
};

const TYPE_HOST_REGISTER = "host_register";
const TYPE_HOST_REGISTERED = "host_registered";
const TYPE_JOIN = "join";
const TYPE_JOIN_ACK = "join_ack";
const TYPE_CLIENT_LEFT = "client_left";
const TYPE_OFFER = "offer";
const TYPE_ANSWER = "answer";
const TYPE_CANDIDATE = "candidate";
const TYPE_CHAT = "chat";
const TYPE_SERVER_STOPPED = "server_stopped";
const TYPE_ERROR = "error";

const ROOM_CODE_REGEX = /^[A-Z0-9]{6}$/;
const PORT = Number(process.env.PORT ?? "8080");
const HOST = process.env.HOST ?? "0.0.0.0";
const WS_PATH = normalizeWsPath(process.env.WS_PATH ?? "/ws");

const rooms = new Map<string, RoomState>();
const stateBySocket = new WeakMap<WebSocket, ConnectionState>();

const httpServer = createServer(handleHttpRequest);
const wss = new WebSocketServer({ noServer: true });
httpServer.on("upgrade", handleUpgrade);

function normalizeWsPath(raw: string): string {
  const trimmed = (raw ?? "").trim();
  if (!trimmed || trimmed === "/") return "/";
  const withLeadingSlash = trimmed.startsWith("/") ? trimmed : `/${trimmed}`;
  return withLeadingSlash.replace(/\/+$/, "");
}

function pathFromRequest(req: IncomingMessage): string {
  try {
    const host = req.headers.host ?? "localhost";
    const url = new URL(req.url ?? "/", `http://${host}`);
    return url.pathname || "/";
  } catch {
    return "/";
  }
}

function isSupportedWebSocketPath(path: string): boolean {
  // Keep "/" for backward compatibility with older mobile builds.
  return path === "/" || path === WS_PATH;
}

function writeJson(res: ServerResponse, statusCode: number, body: object): void {
  const payload = JSON.stringify(body);
  res.writeHead(statusCode, {
    "Content-Type": "application/json; charset=utf-8",
    "Content-Length": Buffer.byteLength(payload),
  });
  res.end(payload);
}

function handleHttpRequest(req: IncomingMessage, res: ServerResponse): void {
  const method = (req.method ?? "GET").toUpperCase();
  const path = pathFromRequest(req);

  if (method !== "GET") {
    writeJson(res, 405, { ok: false, error: "Method not allowed" });
    return;
  }

  if (path === "/health") {
    writeJson(res, 200, {
      ok: true,
      wsPath: WS_PATH,
      rooms: rooms.size,
      timestamp: new Date().toISOString(),
    });
    return;
  }

  if (path === "/") {
    writeJson(res, 200, {
      ok: true,
      service: "watchyou-signaling",
      wsPath: WS_PATH,
      note: "Use WebSocket protocol to connect.",
    });
    return;
  }

  writeJson(res, 404, { ok: false, error: "Not found" });
}

function handleUpgrade(req: IncomingMessage, socket: Socket, head: Buffer): void {
  const path = pathFromRequest(req);
  if (!isSupportedWebSocketPath(path)) {
    socket.write("HTTP/1.1 404 Not Found\r\nConnection: close\r\n\r\n");
    socket.destroy();
    return;
  }

  wss.handleUpgrade(req, socket, head, (ws) => {
    wss.emit("connection", ws, req);
  });
}

function parseMessage(raw: string): SignalMessage | null {
  try {
    return JSON.parse(raw) as SignalMessage;
  } catch {
    return null;
  }
}

function roomCode(raw: string | undefined): string | null {
  const normalized = (raw ?? "").trim().toUpperCase();
  if (!ROOM_CODE_REGEX.test(normalized)) return null;
  return normalized;
}

function getOrCreateRoom(roomId: string): RoomState {
  const existing = rooms.get(roomId);
  if (existing) return existing;
  const created: RoomState = { clients: new Map<string, WebSocket>() };
  rooms.set(roomId, created);
  return created;
}

function send(ws: WebSocket, message: SignalMessage): void {
  if (ws.readyState === ws.OPEN) {
    ws.send(JSON.stringify(message));
  }
}

function sendError(ws: WebSocket, reason: string): void {
  send(ws, { type: TYPE_ERROR, reason });
}

function routeToClient(room: RoomState, targetClientId: string, message: SignalMessage): void {
  const target = room.clients.get(targetClientId);
  if (!target) return;
  send(target, message);
}

function routeToHost(room: RoomState, message: SignalMessage): void {
  const host = room.host;
  if (!host) return;
  send(host, message);
}

function closeSocket(ws: WebSocket): void {
  try {
    ws.close();
  } catch {
    // best effort
  }
}

function cleanupConnection(ws: WebSocket, reason: string): void {
  const state = stateBySocket.get(ws);
  if (!state || state.closed) return;
  state.closed = true;

  if (!state.role || !state.roomId) return;
  const room = rooms.get(state.roomId);
  if (!room) return;

  if (state.role === "host") {
    if (room.host === ws) {
      room.host = undefined;
      for (const clientSocket of room.clients.values()) {
        send(clientSocket, { type: TYPE_SERVER_STOPPED, reason });
        closeSocket(clientSocket);
      }
      room.clients.clear();
      rooms.delete(state.roomId);
      console.log(`[room:${state.roomId}] host disconnected -> room closed`);
    }
    return;
  }

  if (state.role === "client" && state.clientId) {
    const existing = room.clients.get(state.clientId);
    if (existing === ws) {
      room.clients.delete(state.clientId);
      if (room.host) {
        send(room.host, {
          type: TYPE_CLIENT_LEFT,
          roomId: state.roomId,
          clientId: state.clientId,
        });
      }
    }
    if (!room.host && room.clients.size === 0) {
      rooms.delete(state.roomId);
    }
  }
}

function handleHostRegister(ws: WebSocket, message: SignalMessage): void {
  const roomId = roomCode(message.roomId);
  if (!roomId) {
    sendError(ws, "Room code must be 6 uppercase letters/numbers.");
    return;
  }

  const state = stateBySocket.get(ws)!;
  const room = getOrCreateRoom(roomId);
  if (room.host && room.host !== ws && room.host.readyState === ws.OPEN) {
    sendError(ws, "Room is already hosted by another device.");
    return;
  }

  room.host = ws;
  state.role = "host";
  state.roomId = roomId;
  send(ws, { type: TYPE_HOST_REGISTERED, roomId });
  console.log(`[room:${roomId}] host registered`);
}

function handleJoin(ws: WebSocket, message: SignalMessage): void {
  const roomId = roomCode(message.roomId);
  const clientId = (message.clientId ?? "").trim();
  if (!roomId || !clientId) {
    sendError(ws, "Invalid join payload.");
    return;
  }

  const room = rooms.get(roomId);
  if (!room || !room.host || room.host.readyState !== ws.OPEN) {
    sendError(ws, "Room not found.");
    return;
  }
  if (room.clients.has(clientId)) {
    sendError(ws, "Client ID already in use.");
    return;
  }

  const state = stateBySocket.get(ws)!;
  state.role = "client";
  state.roomId = roomId;
  state.clientId = clientId;
  room.clients.set(clientId, ws);

  send(ws, { type: TYPE_JOIN_ACK, roomId, clientId });
  send(room.host, { type: TYPE_JOIN, roomId, clientId });
  console.log(`[room:${roomId}] client joined: ${clientId}`);
}

function handleRelay(ws: WebSocket, message: SignalMessage): void {
  const state = stateBySocket.get(ws)!;
  if (!state.role || !state.roomId) {
    sendError(ws, "Not registered to a room.");
    return;
  }
  const room = rooms.get(state.roomId);
  if (!room) {
    sendError(ws, "Room not found.");
    return;
  }

  const enriched: SignalMessage = {
    ...message,
    roomId: state.roomId,
    clientId: state.role === "client" ? state.clientId : message.clientId,
  };

  if (state.role === "client") {
    routeToHost(room, enriched);
    return;
  }

  const targetClientId = message.clientId;
  if (!targetClientId) {
    sendError(ws, "Missing target client ID.");
    return;
  }
  routeToClient(room, targetClientId, enriched);
}

function handleChat(ws: WebSocket, message: SignalMessage): void {
  const state = stateBySocket.get(ws)!;
  if (!state.role || !state.roomId) {
    sendError(ws, "Not registered to a room.");
    return;
  }
  const room = rooms.get(state.roomId);
  if (!room) {
    sendError(ws, "Room not found.");
    return;
  }
  const text = (message.text ?? "").trim();
  if (!text) return;

  const sender =
    (message.sender ?? "").trim() ||
    (state.role === "host" ? "Host" : `Client-${state.clientId ?? "Unknown"}`);

  const payload: SignalMessage = {
    type: TYPE_CHAT,
    roomId: state.roomId,
    sender,
    text,
  };

  if (room.host && room.host !== ws) {
    send(room.host, payload);
  }
  for (const clientSocket of room.clients.values()) {
    if (clientSocket !== ws) {
      send(clientSocket, payload);
    }
  }
}

function handleHostStop(ws: WebSocket, message: SignalMessage): void {
  const state = stateBySocket.get(ws)!;
  if (state.role !== "host" || !state.roomId) {
    sendError(ws, "Only host can stop a room.");
    return;
  }
  const room = rooms.get(state.roomId);
  if (!room) return;

  const reason = (message.reason ?? "").trim() || "Host stopped the server";
  for (const clientSocket of room.clients.values()) {
    send(clientSocket, {
      type: TYPE_SERVER_STOPPED,
      roomId: state.roomId,
      reason,
    });
    closeSocket(clientSocket);
  }
  room.clients.clear();
  room.host = undefined;
  rooms.delete(state.roomId);
  console.log(`[room:${state.roomId}] host stopped room`);
}

wss.on("connection", (ws) => {
  stateBySocket.set(ws, {});

  ws.on("message", (data) => {
    const raw = typeof data === "string" ? data : data.toString();
    const message = parseMessage(raw);
    if (!message) {
      sendError(ws, "Malformed signaling payload.");
      return;
    }

    switch (message.type) {
      case TYPE_HOST_REGISTER:
        handleHostRegister(ws, message);
        break;
      case TYPE_JOIN:
        handleJoin(ws, message);
        break;
      case TYPE_OFFER:
      case TYPE_ANSWER:
      case TYPE_CANDIDATE:
        handleRelay(ws, message);
        break;
      case TYPE_CHAT:
        handleChat(ws, message);
        break;
      case TYPE_SERVER_STOPPED:
        handleHostStop(ws, message);
        break;
      default:
        sendError(ws, "Unsupported signaling type.");
        break;
    }
  });

  ws.on("close", () => {
    cleanupConnection(ws, "Host disconnected");
  });

  ws.on("error", () => {
    cleanupConnection(ws, "Connection error");
  });
});

httpServer.listen(PORT, HOST, () => {
  console.log(`WatchYou signaling server listening on http://${HOST}:${PORT}`);
  if (WS_PATH === "/") {
    console.log(`WebSocket endpoint: ws://${HOST}:${PORT}/`);
  } else {
    console.log(`WebSocket endpoint: ws://${HOST}:${PORT}${WS_PATH}`);
    console.log(`Backward compatibility endpoint: ws://${HOST}:${PORT}/`);
  }
});

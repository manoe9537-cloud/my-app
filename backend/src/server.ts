import express, { Request, Response, NextFunction } from "express";
import http from "node:http";
import fs from "node:fs";
import path from "node:path";
import crypto from "node:crypto";
import { WebSocketServer, WebSocket } from "ws";
import Database from "better-sqlite3";
import bcrypt from "bcryptjs";
import jwt from "jsonwebtoken";
import nodemailer from "nodemailer";
import speakeasy from "speakeasy";
import helmet from "helmet";
import cors from "cors";
import rateLimit from "express-rate-limit";

const PORT = Number(process.env.PORT || 8787);
const JWT_SECRET = process.env.JWT_SECRET || crypto.randomBytes(32).toString("hex");
const DB_PATH = process.env.VIBECHAT_DB_PATH || path.join(__dirname, "../es_messenger.db");

const SMTP_HOST = process.env.SMTP_HOST || "smtp.gmail.com";
const SMTP_PORT = Number(process.env.SMTP_PORT || 465);
const SMTP_USER = process.env.SMTP_USER || "";
const SMTP_PASS = process.env.SMTP_PASS || "";
const SMTP_FROM = process.env.SMTP_FROM || SMTP_USER || "no-reply@es-messenger.local";

function createMailTransporter() {
  if (!SMTP_USER || !SMTP_PASS) return null;
  return nodemailer.createTransport({
    host: SMTP_HOST,
    port: SMTP_PORT,
    secure: SMTP_PORT === 465,
    auth: {
      user: SMTP_USER,
      pass: SMTP_PASS,
    },
  });
}

const db = new Database(DB_PATH);
db.pragma("journal_mode = WAL");
db.pragma("foreign_keys = ON");
db.exec(fs.readFileSync(path.join(__dirname, "schema.sql"), "utf8"));

const app = express();
app.use(helmet());
app.use(cors({ origin: process.env.CORS_ORIGIN || false }));
app.use(express.json({ limit: "256kb" }));

const authLimiter = rateLimit({
  windowMs: 60_000,
  max: 10,
  message: { error: "Too many verification attempts. Try again in 1 minute." },
});

interface AuthedRequest extends Request {
  user?: { uid: string; role: string; sessionId: string };
}

function authenticate(req: AuthedRequest, res: Response, next: NextFunction) {
  const header = req.headers.authorization;
  if (!header?.startsWith("Bearer ")) {
    res.status(401).json({ error: "Missing Bearer token" });
    return;
  }
  try {
    const payload = jwt.verify(header.slice(7), JWT_SECRET) as {
      uid: string;
      role: string;
      sessionId: string;
    };
    const session = db
      .prepare("SELECT revoked FROM device_sessions WHERE session_id = ? AND uid = ?")
      .get(payload.sessionId, payload.uid) as { revoked: number } | undefined;
    if (!session || session.revoked === 1) {
      res.status(401).json({ error: "Session revoked" });
      return;
    }
    req.user = payload;
    next();
  } catch {
    res.status(401).json({ error: "Invalid or expired token" });
  }
}

function requireAdmin(req: AuthedRequest, res: Response, next: NextFunction) {
  if (!req.user) {
    res.status(401).json({ error: "Unauthenticated" });
    return;
  }
  const roleRow = db
    .prepare("SELECT u.role, a.uid AS admin_uid FROM users u INNER JOIN admin_roles a ON u.uid = a.uid WHERE u.uid = ?")
    .get(req.user.uid) as { role: string; admin_uid: string } | undefined;

  if (!roleRow || roleRow.role !== "ADMIN") {
    db.prepare(
      "INSERT INTO audit_logs (id, actor_uid, actor_role, action, target_id, outcome, details, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)"
    ).run(
      crypto.randomUUID(),
      req.user.uid,
      req.user.role,
      "UNAUTHORIZED_ADMIN_REQUEST",
      req.path,
      "DENIED",
      "Blocked non-admin access to admin route",
      Date.now()
    );
    res.status(403).json({ error: "Forbidden: ADMIN role required" });
    return;
  }
  next();
}

app.get("/health", (_req, res) => {
  res.json({ status: "ok", app: "ES", uptimeSeconds: Math.floor(process.uptime()) });
});

app.post("/api/auth/otp/request", authLimiter, async (req, res) => {
  const { email, purpose, username, displayName } = req.body || {};
  const cleanEmail = typeof email === "string" ? email.trim().toLowerCase() : "";
  const cleanPurpose = typeof purpose === "string" ? purpose.trim().toUpperCase() : "LOGIN";
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(cleanEmail)) {
    res.status(400).json({ error: "Enter a valid Gmail / email address." });
    return;
  }
  if (!["REGISTER", "LOGIN", "ADMIN_MFA"].includes(cleanPurpose)) {
    res.status(400).json({ error: "Invalid OTP purpose." });
    return;
  }

  const transporter = createMailTransporter();
  if (!transporter) {
    res.status(503).json({
      error: "SMTP mail delivery is not configured on the server. Set SMTP_HOST, SMTP_USER, and SMTP_PASS.",
    });
    return;
  }

  const cleanUser = typeof username === "string" ? username.trim().toLowerCase() : "";
  const cleanName = typeof displayName === "string" ? displayName.trim() : "";

  if (cleanPurpose === "REGISTER") {
    if (!/^[a-z0-9_]{3,24}$/.test(cleanUser) || cleanName.length < 2) {
      res.status(400).json({ error: "Valid username (3-24 chars) and display name required." });
      return;
    }
    const existing = db
      .prepare("SELECT uid FROM users WHERE email = ? OR username = ?")
      .get(cleanEmail, cleanUser);
    if (existing) {
      res.status(409).json({ error: "Email or username already registered." });
      return;
    }
  } else {
    const existing = db
      .prepare("SELECT uid, account_status FROM users WHERE email = ?")
      .get(cleanEmail) as { uid: string; account_status: string } | undefined;
    if (!existing) {
      res.status(404).json({ error: "No account found for this email." });
      return;
    }
    if (existing.account_status === "SUSPENDED") {
      res.status(403).json({ error: "Account suspended." });
      return;
    }
  }

  const challengeKey = `${cleanPurpose}:${cleanEmail}`;
  const now = Date.now();
  const prev = db
    .prepare("SELECT locked_until FROM email_otp_challenges WHERE challenge_key = ?")
    .get(challengeKey) as { locked_until: number } | undefined;
  if (prev && prev.locked_until > now) {
    res.status(429).json({ error: "Verification locked due to repeated failures. Wait 60s." });
    return;
  }

  const otpCode = crypto.randomInt(100000, 1000000).toString();
  const otpHash = await bcrypt.hash(otpCode, 10);
  const expiresAt = now + 600_000;

  db.prepare(
    `INSERT INTO email_otp_challenges (challenge_key, email, purpose, otp_hash, expires_at, attempts_used, locked_until, pending_username, pending_display_name, created_at)
     VALUES (?, ?, ?, ?, ?, 0, 0, ?, ?, ?)
     ON CONFLICT(challenge_key) DO UPDATE SET
       otp_hash = excluded.otp_hash,
       expires_at = excluded.expires_at,
       attempts_used = 0,
       locked_until = 0,
       pending_username = excluded.pending_username,
       pending_display_name = excluded.pending_display_name,
       created_at = excluded.created_at`
  ).run(challengeKey, cleanEmail, cleanPurpose, otpHash, expiresAt, cleanUser, cleanName, now);

  try {
    await transporter.sendMail({
      from: SMTP_FROM,
      to: cleanEmail,
      subject: `ES Verification Code: ${otpCode}`,
      text: `Your ES verification code is ${otpCode}. It expires in 10 minutes. Never share this code with anyone.`,
      html: `<div style="font-family:sans-serif;padding:24px"><h2>ES Messenger Verification</h2><p>Use the 6-digit code below to continue:</p><h1 style="letter-spacing:6px">${otpCode}</h1><p>This code expires in 10 minutes.</p></div>`,
    });
    res.json({
      sent: true,
      deliveredVia: "GMAIL_SMTP",
      expiresInSeconds: 600,
      message: `Verification code sent to ${cleanEmail}. Check your Gmail inbox.`,
    });
  } catch {
    res.status(502).json({ error: "Failed to deliver verification email via SMTP." });
  }
});

app.post("/api/auth/otp/verify", authLimiter, async (req, res) => {
  const { email, code, purpose, username, displayName, publicKeyBase64 } = req.body || {};
  const cleanEmail = typeof email === "string" ? email.trim().toLowerCase() : "";
  const cleanCode = typeof code === "string" ? code.trim() : "";
  const cleanPurpose = typeof purpose === "string" ? purpose.trim().toUpperCase() : "LOGIN";

  if (!/^\d{6}$/.test(cleanCode)) {
    res.status(400).json({ error: "Enter the 6-digit verification code." });
    return;
  }

  const challengeKey = `${cleanPurpose}:${cleanEmail}`;
  const challenge = db
    .prepare("SELECT * FROM email_otp_challenges WHERE challenge_key = ?")
    .get(challengeKey) as
    | {
        otp_hash: string;
        expires_at: number;
        attempts_used: number;
        locked_until: number;
        pending_username: string;
        pending_display_name: string;
      }
    | undefined;

  if (!challenge) {
    res.status(400).json({ error: "Request a verification code first." });
    return;
  }

  const now = Date.now();
  if (challenge.locked_until > now) {
    res.status(429).json({ error: "Verification locked due to repeated invalid codes." });
    return;
  }
  if (challenge.expires_at < now) {
    db.prepare("DELETE FROM email_otp_challenges WHERE challenge_key = ?").run(challengeKey);
    res.status(400).json({ error: "Verification code expired." });
    return;
  }

  const matched = await bcrypt.compare(cleanCode, challenge.otp_hash);
  if (!matched) {
    const failures = challenge.attempts_used + 1;
    const lockedUntil = failures >= 5 ? now + 60_000 : 0;
    db.prepare("UPDATE email_otp_challenges SET attempts_used = ?, locked_until = ? WHERE challenge_key = ?").run(
      failures,
      lockedUntil,
      challengeKey
    );
    res.status(401).json({ error: "Invalid verification code." });
    return;
  }

  db.prepare("DELETE FROM email_otp_challenges WHERE challenge_key = ?").run(challengeKey);

  if (cleanPurpose === "REGISTER") {
    const finalUser = challenge.pending_username || String(username || "").trim().toLowerCase();
    const finalName = challenge.pending_display_name || String(displayName || finalUser).trim();
    const uid = `usr_${crypto.randomUUID().replace(/-/g, "").slice(0, 12)}`;
    try {
      const tx = db.transaction(() => {
        db.prepare(
          "INSERT INTO users (uid, username, email, password_hash, role, account_status, public_key_base64, created_at, updated_at) VALUES (?, ?, ?, '', 'MEMBER', 'ACTIVE', ?, ?, ?)"
        ).run(uid, finalUser, cleanEmail, String(publicKeyBase64 || ""), now, now);
        db.prepare("INSERT INTO profiles (uid, display_name, updated_at) VALUES (?, ?, ?)").run(uid, finalName, now);
      });
      tx();
      const sessionId = `sess_${crypto.randomUUID().slice(0, 10)}`;
      db.prepare(
        "INSERT INTO device_sessions (session_id, uid, device_name, is_admin_session, revoked, last_active_at, created_at) VALUES (?, ?, 'Android Client', 0, 0, ?, ?)"
      ).run(sessionId, uid, now, now);
      const token = jwt.sign({ uid, role: "MEMBER", sessionId }, JWT_SECRET, { expiresIn: "7d" });
      res.status(201).json({
        uid,
        username: finalUser,
        displayName: finalName,
        email: cleanEmail,
        token,
        role: "MEMBER",
        mfaRequired: false,
      });
    } catch {
      res.status(409).json({ error: "Username or email already registered." });
    }
    return;
  }

  const user = db
    .prepare(
      "SELECT u.uid, u.username, u.email, u.role, u.account_status, p.display_name FROM users u LEFT JOIN profiles p ON u.uid = p.uid WHERE u.email = ?"
    )
    .get(cleanEmail) as
    | { uid: string; username: string; email: string; role: string; account_status: string; display_name: string | null }
    | undefined;
  if (!user) {
    res.status(404).json({ error: "User not found." });
    return;
  }
  if (user.account_status === "SUSPENDED") {
    res.status(403).json({ error: "Account suspended." });
    return;
  }
  const sessionId = `sess_${crypto.randomUUID().slice(0, 10)}`;
  db.prepare(
    "INSERT INTO device_sessions (session_id, uid, device_name, is_admin_session, revoked, last_active_at, created_at) VALUES (?, ?, 'Android Client', 0, 0, ?, ?)"
  ).run(sessionId, user.uid, now, now);
  const token = jwt.sign({ uid: user.uid, role: user.role, sessionId }, JWT_SECRET, { expiresIn: "7d" });
  res.json({
    uid: user.uid,
    username: user.username,
    displayName: user.display_name || user.username,
    email: user.email,
    token,
    role: user.role,
    mfaRequired: user.role === "ADMIN",
  });
});

app.post("/api/messages", authenticate, (req: AuthedRequest, res) => {
  const { id, conversationId, ciphertextBase64, ivBase64, messageType } = req.body || {};
  const member = db
    .prepare("SELECT 1 FROM conversation_members WHERE conversation_id = ? AND uid = ?")
    .get(conversationId, req.user!.uid);
  if (!member) {
    res.status(403).json({ error: "Not a member of this conversation" });
    return;
  }
  const msgId = String(id || crypto.randomUUID());
  const now = Date.now();
  db.prepare(
    "INSERT INTO messages (id, conversation_id, sender_uid, ciphertext_base64, iv_base64, message_type, created_at) VALUES (?, ?, ?, ?, ?, ?, ?)"
  ).run(msgId, conversationId, req.user!.uid, String(ciphertextBase64), String(ivBase64), String(messageType || "TEXT"), now);
  res.status(201).json({ id: msgId, conversationId, senderId: req.user!.uid, ciphertextBase64, ivBase64, messageType, createdAt: now });
});

// Admin endpoints — strictly enforces ADMIN DB role + never exposes private E2EE messages
app.get("/api/admin/stats", authenticate, requireAdmin, (_req, res) => {
  const totalUsers = (db.prepare("SELECT COUNT(*) AS c FROM users").get() as { c: number }).c;
  const activeUsers = (db.prepare("SELECT COUNT(*) AS c FROM users WHERE account_status = 'ACTIVE'").get() as { c: number }).c;
  const openReports = (db.prepare("SELECT COUNT(*) AS c FROM reports WHERE status = 'OPEN'").get() as { c: number }).c;
  const totalMessagesEncrypted = (db.prepare("SELECT COUNT(*) AS c FROM messages").get() as { c: number }).c;
  res.json({ totalUsers, activeUsers, openReports, totalMessagesEncrypted, serverUptimeSeconds: Math.floor(process.uptime()) });
});

app.post("/api/admin/mfa/verify", authLimiter, authenticate, requireAdmin, (req: AuthedRequest, res) => {
  const { totpCode } = req.body || {};
  const row = db.prepare("SELECT mfa_secret FROM users WHERE uid = ?").get(req.user!.uid) as { mfa_secret: string | null } | undefined;
  if (!row?.mfa_secret) {
    res.status(400).json({ error: "MFA not enrolled" });
    return;
  }
  const verified = speakeasy.totp.verify({ secret: row.mfa_secret, encoding: "base32", token: String(totpCode || ""), window: 1 });
  if (!verified) {
    res.status(401).json({ error: "Invalid TOTP code" });
    return;
  }
  res.json({ verified: true });
});

app.delete("/api/account", authenticate, (req: AuthedRequest, res) => {
  db.prepare("DELETE FROM users WHERE uid = ?").run(req.user!.uid);
  res.json({ deleted: true });
});

const server = http.createServer(app);
const wss = new WebSocketServer({ server, path: "/ws" });
const socketsByUid = new Map<string, Set<WebSocket>>();

wss.on("connection", (ws, req) => {
  const url = new URL(req.url || "/", `http://${req.headers.host}`);
  const uid = url.searchParams.get("uid") || "";
  if (!uid) {
    ws.close(1008, "uid required");
    return;
  }
  if (!socketsByUid.has(uid)) socketsByUid.set(uid, new Set());
  socketsByUid.get(uid)!.add(ws);

  ws.on("message", (raw) => {
    try {
      const event = JSON.parse(raw.toString());
      if (event.toUid && socketsByUid.has(event.toUid)) {
        for (const peerWs of socketsByUid.get(event.toUid)!) {
          if (peerWs.readyState === WebSocket.OPEN) peerWs.send(JSON.stringify(event));
        }
      }
    } catch {
      // Ignore malformed JSON frames
    }
  });

  ws.on("close", () => {
    socketsByUid.get(uid)?.delete(ws);
  });
});

server.listen(PORT, () => {
  console.log(`ES backend listening on port ${PORT}`);
});

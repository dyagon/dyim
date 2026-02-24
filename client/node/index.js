const net = require('net');
const path = require('path');
const protobuf = require('protobufjs');

const AUTH_BASE = process.env.AUTH_BASE || 'http://localhost:8082';
const DISPATCH_BASE = process.env.DISPATCH_BASE || 'http://localhost:8083';
const HEARTBEAT_INTERVAL_SEC = Number(process.env.HEARTBEAT_INTERVAL_SEC || 30);

async function main() {
  if (typeof fetch !== 'function') {
    console.error('需要 Node.js >= 18（内置 fetch）');
    process.exit(1);
  }

  const protoPath = path.join(__dirname, '../../dyim-shared/src/main/proto/packet.proto');
  const root = await protobuf.load(protoPath);
  const Packet = root.lookupType('dyim.protocol.Packet');
  const PacketTypeEnum = root.lookupEnum('dyim.protocol.PacketType');
  const PacketType = PacketTypeEnum.values;

  // 1. Auth 登录
  const loginRes = await fetch(AUTH_BASE + '/login', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ username: 'node-client' })
  });
  if (!loginRes.ok) {
    console.error('Login failed', loginRes.status, await loginRes.text());
    process.exit(1);
  }
  const loginJson = await loginRes.json();
  const token = loginJson.token;
  const uid = loginJson.uid;
  console.log('Login OK uid=%s token=%s', uid, token);

  // 2. Dispatcher 获取 Gateway
  const gwRes = await fetch(DISPATCH_BASE + '/gateways');
  if (!gwRes.ok) {
    console.error('Gateways failed', gwRes.status, await gwRes.text());
    process.exit(1);
  }
  const gwJson = await gwRes.json();
  const gateways = gwJson.gateways || [];
  if (!gateways.length) {
    console.error('No gateway from dispatcher:', gwJson);
    process.exit(1);
  }
  const [host, portStr] = String(gateways[0]).split(':');
  const port = Number(portStr || 9090);
  console.log('Use gateway %s:%d', host, port);

  // 3. 建立 TCP 连接
  await connectTcp({ host, port, Packet, PacketType, token });
}

function encodePacket(Packet, obj) {
  const err = Packet.verify(obj);
  if (err) throw new Error(err);
  const msg = Packet.create(obj);
  const payload = Packet.encode(msg).finish();
  const buf = Buffer.alloc(4 + payload.length);
  buf.writeInt32BE(payload.length, 0);
  Buffer.from(payload).copy(buf, 4);
  return buf;
}

async function connectTcp({ host, port, Packet, PacketType, token }) {
  return new Promise((resolve, reject) => {
    const socket = net.createConnection({ host, port }, () => {
      console.log('TCP connected');

      // 发送 Login 包
      const loginPacket = {
        type: PacketType.LOGIN,
        login: { token }
      };
      socket.write(encodePacket(Packet, loginPacket));

      // 发送 Chat 包
      const chatPacket = {
        type: PacketType.CHAT,
        chat: { content: 'Hello from node client', to_uid: 0 }
      };
      setTimeout(() => {
        socket.write(encodePacket(Packet, chatPacket));
        console.log('Sent Chat');
      }, 500);

      // 定时 Heartbeat
      setInterval(() => {
        if (socket.destroyed) return;
        const hbPacket = {
          type: PacketType.HEARTBEAT,
          heartbeat: { timestamp: Date.now() }
        };
        socket.write(encodePacket(Packet, hbPacket));
        console.log('Sent Heartbeat');
      }, HEARTBEAT_INTERVAL_SEC * 1000);

      resolve();
    });

    let buffer = Buffer.alloc(0);

    socket.on('data', (chunk) => {
      buffer = Buffer.concat([buffer, chunk]);
      while (buffer.length >= 4) {
        const len = buffer.readInt32BE(0);
        if (buffer.length < 4 + len) break;
        const body = buffer.slice(4, 4 + len);
        buffer = buffer.slice(4 + len);
        try {
          const packet = Packet.decode(body);
          handleIncoming(packet, PacketType);
        } catch (e) {
          console.error('Decode packet error', e);
        }
      }
    });

    socket.on('error', (err) => {
      console.error('TCP error', err);
      reject(err);
    });

    socket.on('close', () => {
      console.log('TCP closed');
    });
  });
}

function handleIncoming(packet, PacketType) {
  switch (packet.type) {
    case PacketType.LOGIN_ACK:
      console.log('LoginAck uid=%s code=%s', packet.login_ack && packet.login_ack.uid, packet.login_ack && packet.login_ack.code);
      break;
    case PacketType.CHAT_ACK:
      console.log('ChatAck msgId=%s code=%s', packet.chat_ack && packet.chat_ack.msg_id, packet.chat_ack && packet.chat_ack.code);
      break;
    case PacketType.HEARTBEAT_ACK:
      console.log('HeartbeatAck serverTime=%s', packet.heartbeat_ack && packet.heartbeat_ack.server_time);
      break;
    default:
      break;
  }
}

main().catch((err) => {
  console.error(err);
  process.exit(1);
});

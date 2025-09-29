const express = require("express");
const http = require("http");
const WebSocket = require("ws");
const path = require("path");
const mysql = require("mysql2/promise");
const cors = require("cors");

const app = express();
const server = http.createServer(app);
const wss = new WebSocket.Server({ server });

app.use(express.json());
app.use(cors());

// Database connection pool
const pool = mysql.createPool({
  host: 'localhost',
  user: 'root',
  password: 'password',
  database: 'server_monitoring',
  waitForConnections: true,
  connectionLimit: 10,
  queueLimit: 0
});

// Test database connection
pool.getConnection()
  .then(connection => {
    console.log("✅ Database connected");
    connection.release();
  })
  .catch(err => {
    console.error("❌ Database connection failed:", err.message);
  });

app.get("/", (req, res) => {
  res.sendFile(path.join(__dirname, "dashboard.html"));
});

wss.on("connection", ws => {
  console.log("🔗 Dashboard connected");
});

app.post("/data", async (req, res) => {
  console.log("📩 Data received:", req.body);

  wss.clients.forEach(client => {
    if (client.readyState === WebSocket.OPEN) {
      client.send(JSON.stringify(req.body));
    }
  });

  try {
    const { client, cpu, memUsed, memTotal, memPercent, uptime } = req.body;
    
    const query = `
      INSERT INTO server_metrics 
      (timestamp, client_name, cpu_usage, memory_used, memory_total, memory_percent, uptime) 
      VALUES (NOW(), ?, ?, ?, ?, ?, ?)
    `;
    
    await pool.execute(query, [client, cpu, memUsed, memTotal, memPercent, uptime]);
    console.log("✅ Saved to DB:", client);
  } catch (error) {
    console.error("❌ DB Error:", error.message);
  }

  res.sendStatus(200);
});

app.get("/api/metrics", async (req, res) => {
  try {
    const limit = req.query.limit || 100;
    const query = `SELECT * FROM server_metrics ORDER BY timestamp DESC LIMIT ?`;
    const [rows] = await pool.execute(query, [parseInt(limit)]);
    res.json({ success: true, data: rows });
  } catch (error) {
    res.status(500).json({ success: false, error: error.message });
  }
});

app.get("/api/metrics/:clientName", async (req, res) => {
  try {
    const { clientName } = req.params;
    const limit = req.query.limit || 100;
    const query = `SELECT * FROM server_metrics WHERE client_name = ? ORDER BY timestamp DESC LIMIT ?`;
    const [rows] = await pool.execute(query, [clientName, parseInt(limit)]);
    res.json({ success: true, data: rows });
  } catch (error) {
    res.status(500).json({ success: false, error: error.message });
  }
});

app.get("/api/stats/:clientName", async (req, res) => {
  try {
    const { clientName } = req.params;
    const query = `
      SELECT 
        AVG(cpu_usage) as avg_cpu,
        MAX(cpu_usage) as max_cpu,
        AVG(memory_percent) as avg_memory,
        MAX(memory_percent) as max_memory,
        COUNT(*) as total_records
      FROM server_metrics 
      WHERE client_name = ?
      AND timestamp >= DATE_SUB(NOW(), INTERVAL 24 HOUR)
    `;
    const [rows] = await pool.execute(query, [clientName]);
    res.json({ success: true, data: rows[0] });
  } catch (error) {
    res.status(500).json({ success: false, error: error.message });
  }
});

const PORT = 8080;
server.listen(PORT, () => {
  console.log(`✅ Server running at http://localhost:${PORT}`);
});
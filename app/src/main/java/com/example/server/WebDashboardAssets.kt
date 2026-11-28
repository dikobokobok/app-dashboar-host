package com.example.server

import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

object WebDashboardAssets {

    val dashboardHtml: String = """
<!DOCTYPE html>
<html lang="id">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>PocketServer — Web Dashboard</title>
  <style>
    :root {
      --bg: #0a0b0d;
      --surface: #121417;
      --elevated: #1b1e23;
      --border: #2c313a;
      --cyan: #ff4f00;
      --emerald: #00e676;
      --amber: #ffb300;
      --red: #ff2a54;
      --text: #f2f0e8;
      --muted: #9a9890;
      --mono: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
      --sans: system-ui, -apple-system, Segoe UI, Roboto, sans-serif;
    }
    * { box-sizing: border-box; }
    body {
      margin: 0; background: var(--bg); color: var(--text); font-family: var(--sans);
      display: flex; min-height: 100vh; flex-direction: column;
    }
    header {
      display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between;
      gap: 12px; padding: 14px 20px; background: var(--surface); border-bottom: 1px solid var(--border);
      position: sticky; top: 0; z-index: 20;
    }
    .brand { display: flex; align-items: center; gap: 12px; }
    .dot {
      width: 10px; height: 10px; border-radius: 50%; background: var(--emerald);
      box-shadow: 0 0 10px var(--emerald);
    }
    .brand h1 { margin: 0; font-size: 16px; letter-spacing: 0.06em; font-family: var(--mono); text-transform: uppercase; }
    .pill {
      font-family: var(--mono); font-size: 11px; padding: 4px 10px; border-radius: 2px;
      background: var(--elevated); border: 1px solid var(--border); color: var(--cyan); font-weight: 700;
    }
    .nav-tabs {
      display: flex; flex-wrap: wrap; gap: 0; padding: 0 20px; background: var(--surface);
      border-bottom: 1px solid var(--border);
    }
    .tab-btn {
      background: transparent; color: var(--muted); border: none; border-right: 1px solid var(--border);
      border-top: 3px solid transparent;
      padding: 12px 18px; border-radius: 0; cursor: pointer; font-weight: 700; font-size: 12px;
      font-family: var(--mono); letter-spacing: 0.06em; text-transform: uppercase;
    }
    .tab-btn.active {
      background: var(--elevated); color: var(--text); border-top-color: var(--cyan);
    }
    main { flex: 1; padding: 20px; max-width: 1280px; width: 100%; margin: 0 auto; }
    .panel { display: none; }
    .panel.active { display: block; }
    .grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(220px, 1fr)); gap: 12px; margin-bottom: 18px; }
    .card {
      background: var(--surface); border: 1px solid var(--border); border-radius: 2px; padding: 16px;
    }
    .card-label { font-size: 11px; color: var(--muted); text-transform: uppercase; letter-spacing: 0.08em; font-family: var(--mono); font-weight: 700; }
    .card-val { font-size: 26px; font-weight: 700; margin-top: 6px; font-family: var(--mono); }
    .card-sub { font-size: 12px; color: var(--muted); margin-top: 4px; font-family: var(--mono); }
    .progress { height: 6px; background: var(--bg); border-radius: 1px; overflow: hidden; margin-top: 10px; border: 1px solid var(--border); }
    .progress > div { height: 100%; background: var(--cyan); transition: width .3s ease; }
    .btn {
      background: var(--cyan); color: #0a0b0d; border: 1px solid var(--cyan); padding: 9px 14px; border-radius: 2px;
      font-weight: 700; cursor: pointer; font-size: 12px; font-family: var(--mono); letter-spacing: 0.04em;
      text-decoration: none; display: inline-flex; align-items: center; gap: 6px; text-transform: uppercase;
    }
    .btn.secondary { background: var(--elevated); color: var(--text); border: 1px solid var(--border); }
    .btn.danger { background: rgba(255,42,84,.15); color: var(--red); border: 1px solid rgba(255,42,84,.45); }
    .term-window {
      background: #070809; border: 1px solid var(--border); border-radius: 2px; overflow: hidden;
    }
    .term-header {
      background: var(--surface); border-bottom: 1px solid var(--border); padding: 10px 14px;
      display: flex; align-items: center; justify-content: space-between; gap: 10px;
    }
    .term-dots { display: flex; align-items: center; gap: 7px; }
    .term-dot { width: 9px; height: 9px; border-radius: 50%; }
    .term-title { font-family: var(--mono); font-size: 12px; color: var(--text); font-weight: 700; }
    .terminal-box {
      background: #070809; padding: 14px; font-family: var(--mono); font-size: 13px;
      height: 430px; overflow-y: auto; line-height: 1.55; white-space: pre-wrap; word-break: break-word;
    }
    .term-input-row {
      display: flex; align-items: center; gap: 8px; background: var(--surface);
      border-top: 1px solid var(--border); padding: 10px 14px; font-family: var(--mono); font-size: 13px;
    }
    .prompt-user { color: var(--emerald); font-weight: 700; }
    .prompt-path { color: #00d2ff; font-weight: 700; }
    .prompt-dollar { color: var(--cyan); font-weight: 700; }
    .term-inline-input {
      background: transparent; border: none; outline: none; color: var(--text);
      font-family: var(--mono); font-size: 13px; flex: 1; padding: 2px 4px;
    }
    .log-line { margin-bottom: 4px; }
    .log-ts { color: var(--muted); }
    .log-HTTP { color: #9a9890; font-size: 12px; }
    .log-CMD { color: var(--text); }
    .log-JS { color: #00d2ff; }
    .log-PHP { color: var(--cyan); }
    .log-SQL { color: var(--amber); }
    .log-ERROR { color: var(--red); }
    .log-INFO { color: var(--emerald); }
    .cmd-bar { display: flex; gap: 10px; margin-top: 12px; }
    input, textarea, select {
      background: var(--bg); color: var(--text); border: 1px solid var(--border); border-radius: 2px;
      padding: 10px 12px; font-family: var(--mono); font-size: 13px; width: 100%;
    }
    .split { display: grid; grid-template-columns: 320px 1fr; gap: 16px; }
    @media (max-width: 860px) { .split { grid-template-columns: 1fr; } }
    .file-list { max-height: 460px; overflow-y: auto; display: flex; flex-direction: column; gap: 4px; }
    .file-item {
      display: flex; justify-content: space-between; align-items: center; padding: 9px 10px;
      border-radius: 2px; background: var(--elevated); border: 1px solid var(--border); cursor: pointer; font-size: 13px;
    }
    .file-item:hover { border-color: var(--cyan); }
    table { width: 100%; border-collapse: collapse; font-family: var(--mono); font-size: 12px; }
    th, td { padding: 8px 10px; border-bottom: 1px solid var(--border); text-align: left; }
    th { color: var(--cyan); background: var(--elevated); position: sticky; top: 0; text-transform: uppercase; }
    .table-wrap { max-height: 360px; overflow: auto; border: 1px solid var(--border); border-radius: 2px; margin-top: 12px; }
    .chip-row { display: flex; flex-wrap: wrap; gap: 6px; margin-bottom: 12px; }
    .chip {
      font-family: var(--mono); font-size: 11px; padding: 6px 10px; border-radius: 2px; font-weight: 700;
      background: var(--elevated); border: 1px solid var(--border); color: var(--text); cursor: pointer;
    }
    .modal-backdrop {
      position: fixed; inset: 0; background: rgba(0,0,0,0.8); display: none;
      align-items: center; justify-content: center; z-index: 50; padding: 20px;
    }
    .modal-backdrop.open { display: flex; }
  </style>
</head>
<body>
  <header>
    <div class="brand">
      <div class="dot" id="statusDot"></div>
      <div>
        <h1>SYS.01 // POCKETSERVER // TELEMETRY &amp; CONTROL</h1>
        <div class="card-sub" id="hostLabel">Menghubungkan ke perangkat Android...</div>
      </div>
    </div>
    <div style="display:flex; gap:10px; align-items:center; flex-wrap:wrap;">
      <span class="pill" id="uptimePill">UPTIME 0s</span>
      <a class="btn secondary" href="/site/" target="_blank">WEB ROOT (/site/)</a>
    </div>
  </header>

  <nav class="nav-tabs">
    <button class="tab-btn active" onclick="switchTab('monitor', this)">[01] SRV // MONITOR</button>
    <button class="tab-btn" onclick="switchTab('terminal', this)">[02] TTY // TERMINAL</button>
    <button class="tab-btn" onclick="switchTab('files', this)">[03] FS // STORAGE</button>
    <button class="tab-btn" onclick="switchTab('sql', this)">[04] SQL // STUDIO</button>
  </nav>

  <main>
    <section id="tab-monitor" class="panel active">
      <div class="grid">
        <div class="card">
          <div class="card-label">CPU Perangkat</div>
          <div class="card-val" id="mCpu">0%</div>
          <div class="progress"><div id="barCpu" style="width:0%"></div></div>
          <div class="card-sub">Proses &amp; beban runtime lokal</div>
        </div>
        <div class="card">
          <div class="card-label">Memori (RAM)</div>
          <div class="card-val" id="mRam">0 MB</div>
          <div class="progress"><div id="barRam" style="width:0%; background:#10b981;"></div></div>
          <div class="card-sub" id="mHeap">Heap: 0 / 0 MB</div>
        </div>
        <div class="card">
          <div class="card-label">Baterai &amp; Suhu</div>
          <div class="card-val" id="mBat">100%</div>
          <div class="progress"><div id="barBat" style="width:100%; background:#f59e0b;"></div></div>
          <div class="card-sub" id="mBatSub">30.0°C</div>
        </div>
        <div class="card">
          <div class="card-label">Trafik HTTP</div>
          <div class="card-val" id="mReq">0</div>
          <div class="card-sub" id="mConn">Koneksi aktif: 0</div>
        </div>
      </div>

      <div class="card">
        <div class="card-label" style="margin-bottom:10px;">Port Aktif &amp; Layanan Runtime</div>
        <div class="table-wrap" style="margin-top:0;">
          <table>
            <thead><tr><th>Protokol</th><th>Bind Address</th><th>Port</th><th>Layanan</th></tr></thead>
            <tbody id="portsBody"></tbody>
          </table>
        </div>
      </div>
    </section>

    <section id="tab-terminal" class="panel">
      <div class="chip-row">
        <button class="chip" onclick="runTerm('neofetch')">$ neofetch</button>
        <button class="chip" onclick="runTerm('ls -l')">$ ls -l</button>
        <button class="chip" onclick="runTerm('status')">$ status</button>
        <button class="chip" onclick="runTerm('node api/hello.js')">$ node api/hello.js</button>
        <button class="chip" onclick="runTerm('php info.php')">$ php info.php</button>
        <button class="chip" onclick="runTerm('sql SHOW TABLES')">$ sql SHOW TABLES</button>
        <button class="chip" onclick="runTerm('ps')">$ ps</button>
        <button class="chip" onclick="runTerm('free')">$ free</button>
        <button class="chip" onclick="runTerm('help')">$ help</button>
        <button class="chip" onclick="clearLogs()">CTRL+L (Clear)</button>
      </div>
      <div class="term-window">
        <div class="term-header">
          <div class="term-dots">
            <span class="term-dot" style="background:#ef4444;"></span>
            <span class="term-dot" style="background:#f59e0b;"></span>
            <span class="term-dot" style="background:#10b981;"></span>
            <span class="term-title" id="termHeaderTitle">u0_a241@pocketserver: ~ (bash)</span>
          </div>
          <span class="card-sub" style="margin:0;">GNU/Linux Android Shell</span>
        </div>
        <div class="terminal-box" id="termOut" onclick="document.getElementById('termInput').focus()"></div>
        <div class="term-input-row">
          <span><span class="prompt-user">u0_a241@pocketserver</span>:<span class="prompt-path" id="termPromptCwd">~</span><span class="prompt-dollar">$</span></span>
          <input class="term-inline-input" id="termInput" placeholder="ketik perintah Linux/Server (neofetch, ls -l, node, php, sql)..." onkeydown="if(event.key==='Enter') sendTerm();" />
          <button class="btn" style="padding:6px 12px; font-size:12px;" onclick="sendTerm()">EXEC</button>
        </div>
      </div>
    </section>

    <section id="tab-files" class="panel">
      <div class="chip-row" style="align-items:center;">
        <select id="storageRoot" style="max-width:220px;" onchange="changeStorageRoot()">
          <option value="workspace">Server Workspace</option>
          <option value="device">Seluruh File Perangkat</option>
        </select>
        <span class="pill" id="curPathBadge">/</span>
        <button class="btn secondary" onclick="goUpDir()">Naik</button>
        <button class="btn secondary" onclick="newFilePrompt()">+ File</button>
        <button class="btn secondary" onclick="newFolderPrompt()">+ Folder</button>
        <button class="btn secondary" onclick="loadFiles()">Muat Ulang</button>
      </div>
      <div id="storageBanner" class="card" style="display:none; border-color:var(--amber); margin-bottom:14px;"></div>
      <div class="split">
        <div class="card">
          <div class="card-label" style="margin-bottom:10px;">Direktori</div>
          <div class="file-list" id="fileList"></div>
        </div>
        <div class="card">
          <div style="display:flex; justify-content:space-between; align-items:center; gap:8px; margin-bottom:10px; flex-wrap:wrap;">
            <span class="pill" id="editingFileLabel">Belum ada file dipilih</span>
            <div style="display:flex; gap:8px;">
              <button class="btn secondary" onclick="runCurrentFile()">Jalankan / Preview</button>
              <button class="btn" onclick="saveCurrentFile()">Simpan File</button>
              <button class="btn danger" onclick="deleteCurrentFile()">Hapus</button>
            </div>
          </div>
          <textarea id="codeEditor" rows="18" placeholder="Pilih file teks di sebelah kiri untuk menyunting kode..."></textarea>
          <pre id="runOutput" style="display:none; margin-top:10px; background:#06090d; padding:12px; border-radius:10px; border:1px solid var(--border); overflow:auto; max-height:180px;"></pre>
        </div>
      </div>
    </section>

    <section id="tab-sql" class="panel">
      <div class="chip-row" style="align-items:center;">
        <select id="dbSelect" style="max-width:210px;" onchange="switchDb()"></select>
        <button class="btn secondary" onclick="createDbPrompt()">+ DB Baru</button>
        <button class="chip" onclick="setSql('SHOW TABLES;')">SHOW TABLES</button>
        <button class="chip" onclick="setSql('SELECT * FROM projects;')">SELECT projects</button>
        <button class="chip" onclick="setSql('DESCRIBE projects;')">DESCRIBE projects</button>
      </div>
      <div class="chip-row" id="tableChips"></div>
      <textarea id="sqlEditor" rows="5">SELECT * FROM projects;</textarea>
      <div style="display:flex; justify-content:space-between; align-items:center; margin-top:10px;">
        <span class="card-sub" id="sqlMeta">Siap menjalankan kueri SQL lokal</span>
        <button class="btn" onclick="runSql()">Jalankan SQL</button>
      </div>
      <div class="table-wrap" id="sqlTableWrap" style="display:none;">
        <table>
          <thead id="sqlHead"></thead>
          <tbody id="sqlBody"></tbody>
        </table>
      </div>
    </section>
  </main>

  <div class="modal-backdrop" id="pinModal">
    <div class="card" style="max-width:360px; width:100%;">
      <h3 style="margin-top:0;">PIN Keamanan Diperlukan</h3>
      <p class="card-sub">Masukkan Access PIN yang diatur di aplikasi PocketServer HP Anda.</p>
      <input id="pinInput" type="password" placeholder="Access PIN" style="margin:12px 0;" />
      <button class="btn" style="width:100%; justify-content:center;" onclick="submitPin()">Buka Dashboard</button>
    </div>
  </div>

<script>
  let accessPin = localStorage.getItem('pocket_pin') || '';
  let currentRoot = 'workspace';
  let currentDir = '';
  let activeFile = null;

  async function api(url, opts = {}) {
    const headers = Object.assign({ 'Content-Type': 'application/json' }, opts.headers || {});
    if (accessPin) headers['X-Server-Pin'] = accessPin;
    const res = await fetch(url, Object.assign({}, opts, { headers }));
    if (res.status === 401) {
      document.getElementById('pinModal').classList.add('open');
      throw new Error('Unauthorized');
    }
    return res.json();
  }

  function submitPin() {
    accessPin = document.getElementById('pinInput').value.trim();
    localStorage.setItem('pocket_pin', accessPin);
    document.getElementById('pinModal').classList.remove('open');
    refreshAll();
  }

  function switchTab(id, btn) {
    document.querySelectorAll('.panel').forEach(p => p.classList.remove('active'));
    document.querySelectorAll('.tab-btn').forEach(b => b.classList.remove('active'));
    document.getElementById('tab-' + id).classList.add('active');
    btn.classList.add('active');
    if (id === 'files') loadFiles();
    if (id === 'sql') loadDbMeta();
  }

  async function refreshStatus() {
    try {
      const data = await api('/api/admin/status');
      const m = data.metrics;
      document.getElementById('hostLabel').textContent = data.primaryUrl + ' • ' + (data.lanAddresses || []).join(', ');
      document.getElementById('uptimePill').textContent = 'UPTIME ' + data.uptimeSeconds + 's';
      document.getElementById('mCpu').textContent = m.cpuUsagePercent + '%';
      document.getElementById('barCpu').style.width = m.cpuUsagePercent + '%';
      const ramPct = m.totalRamMb > 0 ? Math.round((m.usedRamMb / m.totalRamMb) * 100) : 0;
      document.getElementById('mRam').textContent = m.usedRamMb + ' / ' + m.totalRamMb + ' MB';
      document.getElementById('barRam').style.width = ramPct + '%';
      document.getElementById('mHeap').textContent = 'JVM Heap: ' + m.appHeapUsedMb + ' / ' + m.appHeapMaxMb + ' MB';
      document.getElementById('mBat').textContent = m.batteryPercent + '%';
      document.getElementById('barBat').style.width = m.batteryPercent + '%';
      document.getElementById('mBatSub').textContent = m.batteryTempCelsius.toFixed(1) + '°C • ' + m.chargingSource;
      document.getElementById('mReq').textContent = data.totalRequests;
      document.getElementById('mConn').textContent = 'Koneksi aktif: ' + data.activeConnections;

      const tbody = document.getElementById('portsBody');
      tbody.innerHTML = (data.listeningPorts || []).map(p =>
        '<tr><td>' + p.protocol + '</td><td>' + p.bindAddress + '</td><td>' + p.port + '</td><td>' + p.serviceName + '</td></tr>'
      ).join('');
    } catch (e) {}
  }

  function escapeHtml(s) {
    return String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
  }

  function appendLog(entry) {
    const box = document.getElementById('termOut');
    const div = document.createElement('div');
    const msg = String(entry.message || '');
    if (entry.category === 'CMD' && msg.indexOf('__PROMPT__:') === 0) {
      const rest = msg.substring('__PROMPT__:'.length);
      const splitIdx = rest.indexOf('__CMD__:');
      const cwd = splitIdx >= 0 ? rest.substring(0, splitIdx) : '~';
      const cmd = splitIdx >= 0 ? rest.substring(splitIdx + '__CMD__:'.length) : rest;
      div.className = 'log-line';
      div.style.marginTop = '6px';
      div.innerHTML = '<span class="prompt-user">u0_a241@pocketserver</span>:<span class="prompt-path">' + escapeHtml(cwd) + '</span><span class="prompt-dollar">$</span> <b>' + escapeHtml(cmd) + '</b>';
    } else if (entry.category === 'HTTP') {
      div.className = 'log-line log-HTTP';
      div.innerHTML = '<span class="log-ts">' + escapeHtml(entry.timestamp) + '</span> <span style="color:#22d3ee;">httpd:</span> ' + escapeHtml(msg);
    } else {
      div.className = 'log-line log-' + entry.category;
      div.textContent = msg;
    }
    box.appendChild(div);
    if (box.childNodes.length > 350) box.removeChild(box.firstChild);
    box.scrollTop = box.scrollHeight;
  }

  function clearLogs() {
    document.getElementById('termOut').innerHTML = '';
  }

  function connectLogStream() {
    const qs = accessPin ? ('?pin=' + encodeURIComponent(accessPin)) : '';
    const es = new EventSource('/api/admin/logs/stream' + qs);
    es.onmessage = (ev) => {
      try {
        const entry = JSON.parse(ev.data);
        appendLog(entry);
      } catch (e) {}
    };
  }

  async function runTerm(cmd) {
    if (!cmd) return;
    const res = await api('/api/admin/terminal', { method: 'POST', body: JSON.stringify({ command: cmd }) });
    if (res && res.clearScreen) clearLogs();
    if (res && res.cwd) {
      document.getElementById('termPromptCwd').textContent = res.cwd;
      document.getElementById('termHeaderTitle').textContent = 'u0_a241@pocketserver: ' + res.cwd + ' (bash)';
    }
  }

  function sendTerm() {
    const inp = document.getElementById('termInput');
    const cmd = inp.value.trim();
    if (!cmd) return;
    inp.value = '';
    runTerm(cmd);
  }

  function changeStorageRoot() {
    currentRoot = document.getElementById('storageRoot').value;
    currentDir = '';
    activeFile = null;
    loadFiles();
  }

  async function loadFiles() {
    try {
      const data = await api('/api/admin/files?root=' + encodeURIComponent(currentRoot) + '&path=' + encodeURIComponent(currentDir));
      const banner = document.getElementById('storageBanner');
      if (currentRoot === 'device' && !data.hasAllFilesAccess) {
        banner.style.display = 'block';
        banner.innerHTML = 'Izin Akses Semua File belum diberikan di HP. Buka tab <b>Files</b> di aplikasi Android lalu ketuk <b>Izinkan Akses</b>.';
      } else {
        banner.style.display = 'none';
      }
      currentDir = data.currentPath || '';
      document.getElementById('curPathBadge').textContent = currentDir || '/';
      const list = document.getElementById('fileList');
      list.innerHTML = '';
      (data.items || []).forEach(item => {
        const el = document.createElement('div');
        el.className = 'file-item';
        el.innerHTML = '<span>' + (item.isDirectory ? '📁 ' : '📄 ') + item.name + '</span><span class="card-sub">' + (item.isDirectory ? item.sizeBytes + ' item' : item.sizeBytes + ' B') + '</span>';
        el.onclick = () => {
          if (item.isDirectory) {
            currentDir = item.relativePath;
            loadFiles();
          } else {
            openFile(item);
          }
        };
        list.appendChild(el);
      });
    } catch (e) {}
  }

  function goUpDir() {
    if (!currentDir || currentDir === '/') return;
    const parts = currentDir.split('/').filter(Boolean);
    parts.pop();
    currentDir = (currentRoot === 'device' ? '/' : '') + parts.join('/');
    loadFiles();
  }

  async function openFile(item) {
    activeFile = item;
    document.getElementById('editingFileLabel').textContent = item.relativePath || item.name;
    document.getElementById('runOutput').style.display = 'none';
    const data = await api('/api/admin/file?root=' + encodeURIComponent(currentRoot) + '&path=' + encodeURIComponent(item.relativePath));
    if (data.error) {
      document.getElementById('codeEditor').value = '// ' + data.error;
    } else {
      document.getElementById('codeEditor').value = data.content || '';
    }
  }

  async function saveCurrentFile() {
    if (!activeFile) return;
    await api('/api/admin/file', {
      method: 'POST',
      body: JSON.stringify({
        root: currentRoot,
        path: activeFile.relativePath,
        content: document.getElementById('codeEditor').value
      })
    });
    loadFiles();
  }

  async function newFilePrompt() {
    const name = prompt('Nama file baru (mis. test.js):');
    if (!name) return;
    const path = (currentDir ? currentDir.replace(/\/$/, '') + '/' : '') + name;
    await api('/api/admin/file', { method: 'POST', body: JSON.stringify({ root: currentRoot, path, content: '' }) });
    loadFiles();
  }

  async function newFolderPrompt() {
    const name = prompt('Nama folder baru:');
    if (!name) return;
    const path = (currentDir ? currentDir.replace(/\/$/, '') + '/' : '') + name;
    await api('/api/admin/file', { method: 'POST', body: JSON.stringify({ root: currentRoot, path, isDirectory: true }) });
    loadFiles();
  }

  async function deleteCurrentFile() {
    if (!activeFile || !confirm('Hapus ' + activeFile.name + '?')) return;
    await api('/api/admin/file?root=' + encodeURIComponent(currentRoot) + '&path=' + encodeURIComponent(activeFile.relativePath), { method: 'DELETE' });
    activeFile = null;
    document.getElementById('editingFileLabel').textContent = 'Belum ada file dipilih';
    document.getElementById('codeEditor').value = '';
    loadFiles();
  }

  async function runCurrentFile() {
    if (!activeFile) return;
    const outEl = document.getElementById('runOutput');
    if (currentRoot === 'workspace' && (activeFile.extension === 'html' || activeFile.extension === 'php' || activeFile.extension === 'js')) {
      if (activeFile.extension === 'html') {
        window.open('/site/' + activeFile.relativePath, '_blank');
        return;
      }
      const cmd = activeFile.extension === 'php' ? ('php ' + activeFile.relativePath) : ('node ' + activeFile.relativePath);
      const res = await api('/api/admin/terminal', { method: 'POST', body: JSON.stringify({ command: cmd }) });
      outEl.style.display = 'block';
      outEl.textContent = res.output || '';
    }
  }

  async function loadDbMeta() {
    const data = await api('/api/admin/db/list');
    const sel = document.getElementById('dbSelect');
    sel.innerHTML = (data.databases || []).map(d => '<option value="' + d + '"' + (d === data.activeDatabase ? ' selected' : '') + '>' + d + '</option>').join('');
    const chips = document.getElementById('tableChips');
    chips.innerHTML = (data.tables || []).map(t =>
      '<button class="chip" onclick="setSql(\'SELECT * FROM ' + t.name + ' LIMIT 100;\'); runSql();">' + t.name + ' (' + t.rowCount + ')</button>'
    ).join('');
  }

  async function switchDb() {
    const db = document.getElementById('dbSelect').value;
    await api('/api/admin/db/use', { method: 'POST', body: JSON.stringify({ name: db }) });
    loadDbMeta();
  }

  async function createDbPrompt() {
    const name = prompt('Nama database baru (mis. toko.db):');
    if (!name) return;
    await api('/api/admin/db/create', { method: 'POST', body: JSON.stringify({ name }) });
    loadDbMeta();
  }

  function setSql(q) { document.getElementById('sqlEditor').value = q; }

  async function runSql() {
    const sql = document.getElementById('sqlEditor').value;
    const res = await api('/api/admin/db/query', { method: 'POST', body: JSON.stringify({ sql }) });
    const meta = document.getElementById('sqlMeta');
    const wrap = document.getElementById('sqlTableWrap');
    if (!res.success) {
      meta.textContent = 'Error: ' + res.error;
      wrap.style.display = 'none';
      return;
    }
    meta.textContent = res.message + ' (' + res.executionTimeMs + 'ms)';
    if (res.columns && res.columns.length) {
      wrap.style.display = 'block';
      document.getElementById('sqlHead').innerHTML = '<tr>' + res.columns.map(c => '<th>' + c + '</th>').join('') + '</tr>';
      document.getElementById('sqlBody').innerHTML = (res.rows || []).map(r =>
        '<tr>' + r.map(v => '<td>' + String(v).replace(/</g, '&lt;') + '</td>').join('') + '</tr>'
      ).join('');
    } else {
      wrap.style.display = 'none';
    }
    loadDbMeta();
  }

  function refreshAll() {
    refreshStatus();
    loadFiles();
    loadDbMeta();
    connectLogStream();
  }

  refreshAll();
  setInterval(() => { if (!document.hidden) refreshStatus(); }, 3000);
</script>
</body>
</html>
    """.trimIndent()

    val dashboardHtmlBytes: ByteArray by lazy {
        dashboardHtml.toByteArray(Charsets.UTF_8)
    }

    val dashboardHtmlGzipBytes: ByteArray by lazy {
        val bos = ByteArrayOutputStream(8192)
        GZIPOutputStream(bos).use { gzip ->
            gzip.write(dashboardHtmlBytes)
        }
        bos.toByteArray()
    }
}

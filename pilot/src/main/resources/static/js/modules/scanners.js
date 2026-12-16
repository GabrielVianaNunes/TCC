/* ─────────────────────────────────────────────────────────────────
   Módulo: Controle de Scanners 3D
   - Registro de retirada/retorno (T-SCAN Hawk, T-SCAN CS+, etc.)
   - Dados no servidor: scanners são máquinas da categoria SCANNER
     GET /api/maquinas/scanners
     /api/maquinas/{id}/sessoes | manutencoes | agendamentos
───────────────────────────────────────────────────────────────── */
(function () {
  'use strict';

  const BASE = '/api/maquinas';

  function _t(ptBR) { return window.I18n?.t(ptBR) ?? ptBR; }
  function esc(v) {
    return String(v ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  }

  // Imagem e descrição são só apresentação, ligadas pelo número de série
  const APRESENTACAO = {
    'TSH2-2024-001':  { tipo: 'Scanner 3D Portátil a Laser',   img: '/img/ZEISS-ScanHanwk2.jpg' },
    'ATOSQ-2023-001': { tipo: 'Scanner 3D de Luz Estruturada', img: '/img/solutions_atosq_product-1024x768.png' },
  };
  const SELECTS = ['scannerSelect', 'scannerManutScanner', 'scannerAgendScanner'];

  let SCANNERS          = [];
  let allLogs           = [];
  let allManut          = [];
  let allAgend          = [];
  let filterStat        = 'todos';
  let selectedScannerId = '';

  /* ── servidor → formato usado na tela ── */
  const paraLog   = (s, scannerId) => ({ id: s.id, scannerId, responsavel: s.usuario, local: s.local, dataRetirada: s.dataLigada, dataRetorno: s.dataDesligada, observacoes: s.observacao });
  const paraManut = (m, scannerId) => ({ id: m.id, scannerId, tipo: m.tipo, responsavel: m.responsavel, data: m.data, proxima: m.proximaData, status: m.status, observacoes: m.observacao });
  const paraAgend = (a, scannerId) => ({ id: a.id, scannerId, usuario: a.usuario, inicio: a.dataInicio, fim: a.dataFim, motivo: a.motivo, confirmado: a.confirmado });

  async function carregarDados() {
    const maquinas = await Api.get(`${BASE}/scanners`);
    SCANNERS = maquinas.map(m => ({ id: String(m.id), nome: m.nome, sn: m.patrimonioId, tipo: '', ...APRESENTACAO[m.patrimonioId] }));
    const porScanner = await Promise.all(SCANNERS.map(async ({ id }) => {
      const [sessoes, manutencoes, agendamentos] = await Promise.all(
        ['sessoes', 'manutencoes', 'agendamentos'].map(r => Api.get(`${BASE}/${id}/${r}`)));
      return {
        logs:  sessoes.map(s => paraLog(s, id)),
        manut: manutencoes.map(m => paraManut(m, id)),
        agend: agendamentos.map(a => paraAgend(a, id)),
      };
    }));
    allLogs  = porScanner.flatMap(p => p.logs);
    allManut = porScanner.flatMap(p => p.manut);
    allAgend = porScanner.flatMap(p => p.agend);
    if (!SCANNERS.some(x => x.id === selectedScannerId)) selectedScannerId = SCANNERS[0]?.id || '';
  }

  function preencherSelects() {
    SELECTS.forEach(selId => {
      const sel = document.getElementById(selId);
      if (!sel) return;
      sel.length = 1; // mantém o "Selecione o scanner…"
      SCANNERS.forEach(x => sel.add(new Option(x.nome, x.id)));
    });
  }

  /* ── gravação: só avisa sucesso depois que o servidor confirmou ── */
  async function gravar(btnId, modalId, chamada, mensagem) {
    const btn = document.getElementById(btnId);
    btn.disabled = true; btn.textContent = _t('Salvando...');
    try {
      await chamada();
      Toast.success(_t(mensagem));
      Modal.close(modalId);
      await load();
    } catch (err) {
      Toast.error(err.message);
    } finally {
      btn.disabled = false; btn.textContent = _t('Salvar');
    }
  }

  async function remover(titulo, mensagem, url, sucesso) {
    const ok = await Confirm.show({ title: _t(titulo), message: _t(mensagem), confirmText: _t('Excluir'), type: 'danger' });
    if (!ok) return;
    try {
      await Api.del(url);
      Toast.success(_t(sucesso));
      await load();
    } catch (err) {
      Toast.error(err.message);
    }
  }

  /* ── date helpers ── */
  function fmtDT(iso) {
    if (!iso) return '—';
    const d = new Date(iso);
    return d.toLocaleString(window.I18n?.lang() || 'pt-BR', { day:'2-digit', month:'2-digit', year:'numeric', hour:'2-digit', minute:'2-digit' });
  }
  function nowLocal() {
    const d = new Date();
    d.setMinutes(d.getMinutes() - d.getTimezoneOffset());
    return d.toISOString().slice(0, 16);
  }

  /* ── Selecionar scanner ── */
  function selectScanner(id) {
    selectedScannerId = id;
    renderCards();
    updateDetailHeader();
    renderTable();
    renderManut();
    renderAgend();
  }

  /* ── Header do detalhe ── */
  function updateDetailHeader() {
    const header = document.getElementById('scannerDetailHeader');
    if (!header) return;
    const scanner = SCANNERS.find(s => s.id === selectedScannerId);
    if (!scanner) { header.innerHTML = ''; return; }
    const inUse      = allLogs.find(r => r.scannerId === scanner.id && !r.dataRetorno);
    const logsCount  = allLogs.filter(r => r.scannerId === scanner.id).length;
    const manutCount = allManut.filter(r => r.scannerId === scanner.id).length;
    const agendCount = allAgend.filter(r => r.scannerId === scanner.id).length;
    header.innerHTML = `
      <div class="machine-detail__info">
        <div class="machine-detail__title">${scanner.nome}</div>
        <div class="machine-detail__subtitle">${_t(scanner.tipo)} · S/N ${scanner.sn}</div>
        <div style="margin-top:var(--space-3);display:flex;gap:var(--space-2);flex-wrap:wrap;align-items:center">
          <span class="badge ${inUse ? 'badge--danger' : 'badge--success'}">
            <span class="badge-dot"></span>${inUse ? _t('Em uso / Fora do Lab') : _t('Disponível')}
          </span>
        </div>
      </div>
      <div class="machine-detail__kpis">
        <div class="machine-kpi"><div class="machine-kpi__value">${logsCount}</div><div class="machine-kpi__label">Registros</div></div>
        <div class="machine-kpi"><div class="machine-kpi__value">${manutCount}</div><div class="machine-kpi__label">Manutenções</div></div>
        <div class="machine-kpi"><div class="machine-kpi__value">${agendCount}</div><div class="machine-kpi__label">Agendamentos</div></div>
      </div>
      <div class="machine-detail__actions">
        ${inUse ? `
          <button class="btn btn-success btn-sm" onclick="ScannersModule.registrarRetorno(${inUse.id})">
            <svg width="13" height="13" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5"><polyline points="9,14 4,9 9,4"/><path d="M20 20v-7a4 4 0 00-4-4H4"/></svg>
            Registrar Retorno
          </button>
        ` : `
          <button class="btn btn-primary btn-sm" onclick="ScannersModule.abrirModalRetirada('${scanner.id}')">
            <svg width="13" height="13" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5"><line x1="12" y1="5" x2="12" y2="19"/><line x1="5" y1="12" x2="19" y2="12"/></svg>
            Registrar Retirada
          </button>
        `}
      </div>`;
  }

  /* ── load & render ── */
  async function load() {
    try {
      await carregarDados();
    } catch (err) {
      console.error('scanners:', err);
      Toast.error(_t('Não foi possível carregar os scanners.'));
      return;
    }
    preencherSelects();
    renderCards();
    updateDetailHeader();
    renderTable();
    renderManut();
    renderAgend();
  }

  /* ── Scanner Status Cards ── */
  function renderCards() {
    const grid = document.getElementById('scannerGrid');
    if (!grid) return;

    const scanSvg = `<svg width="36" height="36" viewBox="0 0 64 64" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
      <path d="M8 20 Q8 8 20 8 H44 Q56 8 56 20 V44 Q56 56 44 56 H20 Q8 56 8 44 Z"/>
      <circle cx="32" cy="32" r="10"/>
      <line x1="32" y1="8" x2="32" y2="22"/><line x1="32" y1="42" x2="32" y2="56"/>
      <line x1="8" y1="32" x2="22" y2="32"/><line x1="42" y1="32" x2="56" y2="32"/>
      <circle cx="32" cy="32" r="3" fill="currentColor" stroke="none"/>
    </svg>`;

    grid.innerHTML = SCANNERS.map(s => {
      const active   = allLogs.find(r => r.scannerId === s.id && !r.dataRetorno);
      const inUse    = !!active;
      const selected = s.id === selectedScannerId;

      const thumb = s.img
        ? `<div class="scanner-card__thumb"><img src="${s.img}" alt="${s.nome}" /></div>`
        : `<div class="scanner-card__icon">${scanSvg}</div>`;

      return `
        <div class="scanner-card ${inUse ? 'scanner-card--in-use' : 'scanner-card--available'}${selected ? ' scanner-card--selected' : ''}"
             onclick="ScannersModule.selectScanner('${s.id}')">
          ${thumb}
          <div class="scanner-card__info">
            <div class="scanner-card__name">${s.nome}</div>
            <div class="scanner-card__meta">${_t(s.tipo)} · S/N ${s.sn}</div>
            <span class="badge ${inUse ? 'badge--danger' : 'badge--success'}" style="margin-top:6px">
              <span class="badge-dot"></span>${inUse ? _t('Em uso / Fora do Lab') : _t('Disponível')}
            </span>
          </div>
          <div class="scanner-card__actions">
            ${inUse ? `
              <div class="scanner-card__user-info">
                <span><strong>${esc(active.responsavel)}</strong></span>
                <span>${active.local === 'Em Campo' ? 'Em Campo' : 'Laboratório'}</span>
                <span>Saída: ${fmtDT(active.dataRetirada)}</span>
              </div>
              <button class="btn btn-success btn-sm" onclick="event.stopPropagation(); ScannersModule.registrarRetorno(${active.id})">
                <svg width="13" height="13" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5"><polyline points="9,14 4,9 9,4"/><path d="M20 20v-7a4 4 0 00-4-4H4"/></svg>
                Registrar Retorno
              </button>
            ` : `
              <button class="btn btn-primary btn-sm" onclick="event.stopPropagation(); ScannersModule.selectScanner('${s.id}'); ScannersModule.abrirModalRetirada('${s.id}')">
                <svg width="13" height="13" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5"><line x1="12" y1="5" x2="12" y2="19"/><line x1="5" y1="12" x2="19" y2="12"/></svg>
                Registrar Retirada
              </button>
            `}
          </div>
        </div>`;
    }).join('');
  }

  /* ── Registros Table ── */
  function renderTable() {
    const tbody = document.getElementById('scannerLogsBody');
    if (!tbody) return;

    const scannerLogs = allLogs.filter(r => r.scannerId === selectedScannerId);
    const data = filterStat === 'em-uso'    ? scannerLogs.filter(r => !r.dataRetorno)
               : filterStat === 'devolvido' ? scannerLogs.filter(r => !!r.dataRetorno)
               : scannerLogs;

    const sorted = [...data].sort((a, b) => new Date(b.dataRetirada) - new Date(a.dataRetirada));

    if (!sorted.length) {
      EmptyState.table(tbody, 7, _t('Nenhum registro encontrado'), _t('Registre a retirada de um scanner.'));
      return;
    }

    tbody.innerHTML = sorted.map(r => {
      const emUso   = !r.dataRetorno;
      const duracao = calcDuracao(r.dataRetirada, r.dataRetorno);
      const initials = (r.responsavel || '?').split(/\s+/).slice(0, 2).map(w => w[0]?.toUpperCase() || '').join('');

      return `<tr${emUso ? ' style="background:rgba(34,197,94,.04)"' : ''}>
        <td>
          <span style="display:inline-flex;align-items:center;gap:8px">
            <span style="width:28px;height:28px;border-radius:50%;background:var(--color-primary);color:#fff;display:inline-flex;align-items:center;justify-content:center;font-size:11px;font-weight:700;flex-shrink:0">${esc(initials)}</span>
            ${esc(r.responsavel)}
          </span>
        </td>
        <td>${fmtDT(r.dataRetirada)}</td>
        <td>${emUso ? `<span class="badge badge--danger"><span class="badge-dot"></span>${_t('Em uso')}</span>` : fmtDT(r.dataRetorno)}</td>
        <td>${duracao}</td>
        <td>
          ${r.local === 'Em Campo'
            ? `<span class="badge badge--warning"><span class="badge-dot"></span>${_t('Em Campo')}</span>`
            : `<span class="badge badge--neutral"><span class="badge-dot"></span>${_t('Laboratório')}</span>`}
        </td>
        <td style="color:var(--text-muted);font-size:var(--font-size-xs);max-width:200px">${esc(r.observacoes || '—')}</td>
        <td>
          <div style="display:flex;gap:4px">
            ${emUso ? `<button class="btn btn-success btn-sm" onclick="ScannersModule.registrarRetorno(${r.id})" title="Registrar Retorno">
              <svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5"><polyline points="9,14 4,9 9,4"/><path d="M20 20v-7a4 4 0 00-4-4H4"/></svg>
            </button>` : ''}
            <button class="btn btn-ghost btn-sm" onclick="ScannersModule.editar(${r.id})" title="Editar">
              <svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M11 4H4a2 2 0 00-2 2v14a2 2 0 002 2h14a2 2 0 002-2v-7"/><path d="M18.5 2.5a2.121 2.121 0 013 3L12 15l-4 1 1-4 9.5-9.5z"/></svg>
            </button>
            <button class="btn btn-ghost btn-sm" onclick="ScannersModule.excluir(${r.id})" title="Excluir">
              <svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="3,6 5,6 21,6"/><path d="M19,6l-1,14H6L5,6"/><path d="M10,11v6"/><path d="M14,11v6"/></svg>
            </button>
          </div>
        </td>
      </tr>`;
    }).join('');
  }

  function calcDuracao(inicio, fim) {
    if (!inicio) return '—';
    const ms = (fim ? new Date(fim) : new Date()) - new Date(inicio);
    if (ms < 0) return '—';
    const h = Math.floor(ms / 3600000);
    const m = Math.floor((ms % 3600000) / 60000);
    if (h >= 24) { const d = Math.floor(h / 24); return `${d}d ${h % 24}h`; }
    return `${h}h ${m}m`;
  }

  /* ── Modal: Retirada ── */
  function abrirModalRetirada(scannerId) {
    document.getElementById('scannerLogId').value    = '';
    document.getElementById('scannerSelect').value   = scannerId || '';
    document.getElementById('scannerSelect').disabled = false;
    document.getElementById('scannerResp').value     = '';
    document.getElementById('scannerLocal').value    = 'Laboratório';
    document.getElementById('scannerRetirada').value = nowLocal();
    document.getElementById('scannerRetorno').value  = '';
    document.getElementById('scannerObs').value      = '';
    document.getElementById('scannerModalTitle').textContent = _t('Registrar Retirada de Scanner');
    document.getElementById('scannerRetornoGroup').style.display = 'none';
    document.getElementById('scannerLocal').dispatchEvent(new Event('change'));
    Modal.open('modalScannerLog');
  }

  function editar(id) {
    const r = allLogs.find(x => x.id === id);
    if (!r) { Toast.error(_t('Registro não encontrado.')); return; }
    document.getElementById('scannerLogId').value    = r.id;
    document.getElementById('scannerSelect').value   = r.scannerId || '';
    document.getElementById('scannerSelect').disabled = true;
    document.getElementById('scannerResp').value     = r.responsavel || '';
    document.getElementById('scannerLocal').value    = r.local || 'Laboratório';
    document.getElementById('scannerRetirada').value = r.dataRetirada ? r.dataRetirada.slice(0,16) : '';
    document.getElementById('scannerRetorno').value  = r.dataRetorno  ? r.dataRetorno.slice(0,16)  : '';
    document.getElementById('scannerObs').value      = r.observacoes || '';
    document.getElementById('scannerModalTitle').textContent = _t('Editar Registro');
    document.getElementById('scannerRetornoGroup').style.display = '';
    Modal.open('modalScannerLog');
  }

  /* ── Modal: Retorno rápido ── */
  function registrarRetorno(id) {
    const r = allLogs.find(x => x.id === id);
    if (!r) { Toast.error(_t('Registro não encontrado.')); return; }
    editar(id);
    // pre-fill retorno with now
    document.getElementById('scannerRetorno').value = nowLocal();
  }

  /* ── Save ── */
  function salvar() {
    const scannerId    = document.getElementById('scannerSelect').value;
    const responsavel  = document.getElementById('scannerResp').value.trim();
    const local        = document.getElementById('scannerLocal').value;
    const dataRetirada = document.getElementById('scannerRetirada').value;
    const dataRetorno  = document.getElementById('scannerRetorno').value;
    const observacoes  = document.getElementById('scannerObs').value.trim();

    if (!scannerId)   { Toast.warning(_t('Selecione o scanner.')); return; }
    if (!responsavel) { Toast.warning(_t('Informe o responsável.')); return; }
    if (!dataRetirada){ Toast.warning(_t('Informe a data/hora de retirada.')); return; }
    if (dataRetorno && dataRetorno < dataRetirada) {
      Toast.warning(_t('Data de retorno não pode ser anterior à retirada.')); return;
    }

    const id = document.getElementById('scannerLogId').value;
    const url = `${BASE}/${scannerId}/sessoes`;
    const corpo = { usuario: responsavel, local, dataLigada: dataRetirada, dataDesligada: dataRetorno || null, observacao: observacoes };
    gravar('btnSalvarScannerLog', 'modalScannerLog',
      () => id ? Api.patch(`${url}/${id}`, corpo) : Api.post(url, corpo),
      id ? 'Registro atualizado!' : 'Retirada registrada com sucesso!');
  }

  function excluir(id) {
    const r = allLogs.find(x => x.id === id);
    if (!r) return;
    remover('Excluir Registro', 'Confirmar exclusão deste registro?', `${BASE}/${r.scannerId}/sessoes/${id}`, 'Registro excluído.');
  }

  /* ── Manutenção ── */
  function renderManut() {
    const tbody = document.getElementById('scannerManutBody');
    if (!tbody) return;

    const scannerManut = allManut.filter(r => r.scannerId === selectedScannerId);

    if (!scannerManut.length) {
      EmptyState.table(tbody, 8, _t('Nenhuma manutenção registrada'), _t('Registre a primeira manutenção para este scanner.'));
      return;
    }

    const sorted = [...scannerManut].sort((a, b) => new Date(b.data) - new Date(a.data));
    tbody.innerHTML = sorted.map(r => {
      const scanner = SCANNERS.find(s => s.id === r.scannerId) || { nome: r.scannerId };
      const statusClass = r.status === 'Concluída' ? 'badge--success' : r.status === 'Em andamento' ? 'badge--warning' : 'badge--neutral';
      return `<tr>
        <td><strong>${scanner.nome}</strong></td>
        <td>${esc(_t(r.tipo))}</td>
        <td>${esc(r.responsavel)}</td>
        <td>${r.data ? new Date(r.data + 'T00:00').toLocaleDateString(window.I18n?.lang() || 'pt-BR') : '—'}</td>
        <td>${r.proxima ? new Date(r.proxima + 'T00:00').toLocaleDateString(window.I18n?.lang() || 'pt-BR') : '—'}</td>
        <td><span class="badge ${statusClass}"><span class="badge-dot"></span>${esc(_t(r.status))}</span></td>
        <td>${esc(r.observacoes || '—')}</td>
        <td>
          <div style="display:flex;gap:4px">
            <button class="btn btn-ghost btn-sm" onclick="ScannersModule.editarManut(${r.id})" title="Editar">
              <svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M11 4H4a2 2 0 00-2 2v14a2 2 0 002 2h14a2 2 0 002-2v-7"/><path d="M18.5 2.5a2.121 2.121 0 013 3L12 15l-4 1 1-4 9.5-9.5z"/></svg>
            </button>
            <button class="btn btn-ghost btn-sm" onclick="ScannersModule.excluirManut(${r.id})" title="Excluir">
              <svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="3,6 5,6 21,6"/><path d="M19,6l-1,14H6L5,6"/><path d="M10,11v6"/><path d="M14,11v6"/></svg>
            </button>
          </div>
        </td>
      </tr>`;
    }).join('');
  }

  function abrirModalManut(id) {
    if (id) {
      const r = allManut.find(x => x.id === id);
      if (!r) return;
      document.getElementById('scannerManutId').value       = r.id;
      document.getElementById('scannerManutScanner').value  = r.scannerId || '';
      document.getElementById('scannerManutTipo').value     = r.tipo || '';
      document.getElementById('scannerManutResp').value     = r.responsavel || '';
      document.getElementById('scannerManutData').value     = r.data || '';
      document.getElementById('scannerManutProxima').value  = r.proxima || '';
      document.getElementById('scannerManutStatus').value   = r.status || 'Concluída';
      document.getElementById('scannerManutObs').value      = r.observacoes || '';
      document.getElementById('scannerManutModalTitle').textContent = _t('Editar Manutenção');
    } else {
      document.getElementById('scannerManutId').value       = '';
      document.getElementById('scannerManutScanner').value  = selectedScannerId || '';
      document.getElementById('scannerManutTipo').value     = '';
      document.getElementById('scannerManutResp').value     = '';
      document.getElementById('scannerManutData').value     = new Date().toISOString().slice(0, 10);
      document.getElementById('scannerManutProxima').value  = '';
      document.getElementById('scannerManutStatus').value   = 'Concluída';
      document.getElementById('scannerManutObs').value      = '';
      document.getElementById('scannerManutModalTitle').textContent = _t('Registrar Manutenção');
    }
    document.getElementById('scannerManutScanner').disabled = !!id;
    Modal.open('modalScannerManut');
  }

  function salvarManut() {
    const scannerId   = document.getElementById('scannerManutScanner').value;
    const tipo        = document.getElementById('scannerManutTipo').value;
    const responsavel = document.getElementById('scannerManutResp').value.trim();
    const data        = document.getElementById('scannerManutData').value;
    const proxima     = document.getElementById('scannerManutProxima').value;
    const status      = document.getElementById('scannerManutStatus').value;
    const observacoes = document.getElementById('scannerManutObs').value.trim();

    if (!scannerId)   { Toast.warning(_t('Selecione o scanner.')); return; }
    if (!tipo)        { Toast.warning(_t('Selecione o tipo de manutenção.')); return; }
    if (!responsavel) { Toast.warning(_t('Informe o responsável.')); return; }
    if (!data)        { Toast.warning(_t('Informe a data realizada.')); return; }

    const id = document.getElementById('scannerManutId').value;
    const url = `${BASE}/${scannerId}/manutencoes`;
    const corpo = { tipo, responsavel, data, proximaData: proxima || null, status, observacao: observacoes };
    gravar('btnSalvarScannerManut', 'modalScannerManut',
      () => id ? Api.patch(`${url}/${id}`, corpo) : Api.post(url, corpo),
      id ? 'Manutenção atualizada!' : 'Manutenção registrada!');
  }

  function editarManut(id) { abrirModalManut(id); }

  function excluirManut(id) {
    const r = allManut.find(x => x.id === id);
    if (!r) return;
    remover('Excluir Manutenção', 'Confirmar exclusão?', `${BASE}/${r.scannerId}/manutencoes/${id}`, 'Manutenção excluída.');
  }

  /* ── Agendamentos ── */
  function renderAgend() {
    const container = document.getElementById('scannerAgendList');
    if (!container) return;

    const scannerAgend = allAgend.filter(r => r.scannerId === selectedScannerId);

    if (!scannerAgend.length) {
      container.innerHTML = `<div style="text-align:center;padding:var(--space-8);color:var(--text-muted)">
        <p style="margin:0;font-size:var(--font-size-sm)">${_t('Nenhum agendamento encontrado.')}</p>
        <p style="margin:4px 0 0;font-size:var(--font-size-xs)">${_t('Crie o primeiro agendamento para este scanner.')}</p>
      </div>`;
      return;
    }

    const sorted = [...scannerAgend].sort((a, b) => new Date(a.inicio) - new Date(b.inicio));
    container.innerHTML = sorted.map(r => {
      const scanner = SCANNERS.find(s => s.id === r.scannerId) || { nome: r.scannerId };
      const confirmado = r.confirmado === 'true' || r.confirmado === true;
      const past = new Date(r.fim) < new Date();
      return `<div style="display:flex;justify-content:space-between;align-items:center;padding:var(--space-3) var(--space-4);border:1px solid var(--border-color);border-radius:var(--border-radius-md);margin-bottom:var(--space-2);background:var(--color-surface)">
        <div>
          <div style="font-weight:var(--font-weight-semibold);font-size:var(--font-size-sm)">${scanner.nome} — ${esc(r.usuario)}</div>
          <div style="font-size:var(--font-size-xs);color:var(--text-muted);margin-top:2px">${fmtDT(r.inicio)} → ${fmtDT(r.fim)}${r.motivo ? ' · ' + esc(r.motivo) : ''}</div>
        </div>
        <div style="display:flex;align-items:center;gap:var(--space-2)">
          <span class="badge ${past ? 'badge--neutral' : confirmado ? 'badge--success' : 'badge--warning'}">
            <span class="badge-dot"></span>${past ? 'Concluído' : confirmado ? 'Confirmado' : 'Pendente'}
          </span>
          <button class="btn btn-ghost btn-sm" onclick="ScannersModule.editarAgend(${r.id})" title="Editar">
            <svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M11 4H4a2 2 0 00-2 2v14a2 2 0 002 2h14a2 2 0 002-2v-7"/><path d="M18.5 2.5a2.121 2.121 0 013 3L12 15l-4 1 1-4 9.5-9.5z"/></svg>
          </button>
          <button class="btn btn-ghost btn-sm" onclick="ScannersModule.excluirAgend(${r.id})" title="Excluir">
            <svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><polyline points="3,6 5,6 21,6"/><path d="M19,6l-1,14H6L5,6"/><path d="M10,11v6"/><path d="M14,11v6"/></svg>
          </button>
        </div>
      </div>`;
    }).join('');
  }

  function abrirModalAgend(id) {
    if (id) {
      const r = allAgend.find(x => x.id === id);
      if (!r) return;
      document.getElementById('scannerAgendId').value         = r.id;
      document.getElementById('scannerAgendScanner').value    = r.scannerId || '';
      document.getElementById('scannerAgendUsuario').value    = r.usuario || '';
      document.getElementById('scannerAgendInicio').value     = r.inicio ? r.inicio.slice(0, 16) : '';
      document.getElementById('scannerAgendFim').value        = r.fim    ? r.fim.slice(0, 16)    : '';
      document.getElementById('scannerAgendMotivo').value     = r.motivo || '';
      document.getElementById('scannerAgendConfirmado').value = String(r.confirmado);
      document.getElementById('scannerAgendModalTitle').textContent = _t('Editar Agendamento');
    } else {
      document.getElementById('scannerAgendId').value         = '';
      document.getElementById('scannerAgendScanner').value    = selectedScannerId || '';
      document.getElementById('scannerAgendUsuario').value    = '';
      document.getElementById('scannerAgendInicio').value     = nowLocal();
      document.getElementById('scannerAgendFim').value        = '';
      document.getElementById('scannerAgendMotivo').value     = '';
      document.getElementById('scannerAgendConfirmado').value = 'false';
      document.getElementById('scannerAgendModalTitle').textContent = _t('Novo Agendamento');
    }
    document.getElementById('scannerAgendScanner').disabled = !!id;
    Modal.open('modalScannerAgend');
  }

  function salvarAgend() {
    const scannerId  = document.getElementById('scannerAgendScanner').value;
    const usuario    = document.getElementById('scannerAgendUsuario').value.trim();
    const inicio     = document.getElementById('scannerAgendInicio').value;
    const fim        = document.getElementById('scannerAgendFim').value;
    const motivo     = document.getElementById('scannerAgendMotivo').value.trim();
    const confirmado = document.getElementById('scannerAgendConfirmado').value;

    if (!scannerId) { Toast.warning(_t('Selecione o scanner.')); return; }
    if (!usuario)   { Toast.warning(_t('Informe o usuário.')); return; }
    if (!inicio)    { Toast.warning(_t('Informe a data/hora de início.')); return; }
    if (!fim)       { Toast.warning(_t('Informe a data/hora de fim.')); return; }
    if (fim <= inicio) { Toast.warning(_t('A data de fim deve ser após o início.')); return; }

    const id = document.getElementById('scannerAgendId').value;
    const url = `${BASE}/${scannerId}/agendamentos`;
    const corpo = { usuario, dataInicio: inicio, dataFim: fim, motivo, confirmado: confirmado === 'true' };
    gravar('btnSalvarScannerAgend', 'modalScannerAgend',
      () => id ? Api.patch(`${url}/${id}`, corpo) : Api.post(url, corpo),
      id ? 'Agendamento atualizado!' : 'Agendamento criado!');
  }

  function editarAgend(id) { abrirModalAgend(id); }

  function excluirAgend(id) {
    const r = allAgend.find(x => x.id === id);
    if (!r) return;
    remover('Excluir Agendamento', 'Confirmar exclusão?', `${BASE}/${r.scannerId}/agendamentos/${id}`, 'Agendamento excluído.');
  }

  /* ── Scanner detail tabs ── */
  function initScannerDetailTabs() {
    document.querySelectorAll('[data-scanner-tab]').forEach(btn => {
      btn.addEventListener('click', function () {
        document.querySelectorAll('[data-scanner-tab]').forEach(b => b.classList.remove('active'));
        document.querySelectorAll('#section-scanners .detail-tab-panel').forEach(p => p.classList.remove('active'));
        this.classList.add('active');
        const panel = document.getElementById('scanner-tab-' + this.dataset.scannerTab);
        if (panel) panel.classList.add('active');
      });
    });
  }

  /* ── Page-level tabs (CMM / Scanners) ── */
  function initPageTabs() {
    document.querySelectorAll('.maq-page-tab').forEach(btn => {
      btn.addEventListener('click', function () {
        document.querySelectorAll('.maq-page-tab').forEach(b => b.classList.remove('active'));
        document.querySelectorAll('.maq-page-section').forEach(s => s.style.display = 'none');
        this.classList.add('active');
        const target = document.getElementById('section-' + this.dataset.section);
        if (target) target.style.display = '';
      });
    });
  }

  /* ── Local change ── */
  function initLocalToggle() {
    const sel = document.getElementById('scannerLocal');
    if (!sel) return;
    sel.addEventListener('change', function () {
      const hint = document.getElementById('scannerLocalHint');
      if (!hint) return;
      hint.textContent = this.value === 'Em Campo'
        ? '⚠ O scanner sairá dos domínios do laboratório. Certifique-se de que o transporte está autorizado.'
        : '';
    });
  }

  /* ── Filter tabs ── */
  function initFilterTabs() {
    document.querySelectorAll('.scanner-filter-tab').forEach(btn => {
      btn.addEventListener('click', function () {
        document.querySelectorAll('.scanner-filter-tab').forEach(b => b.classList.remove('active'));
        this.classList.add('active');
        filterStat = this.dataset.filter;
        renderTable();
      });
    });
  }

  /* ── Init ── */
  function init() {
    initPageTabs();
    initLocalToggle();
    initFilterTabs();
    initScannerDetailTabs();
    load();

    document.getElementById('btnNovaRetirada')?.addEventListener('click', () => abrirModalRetirada(''));
    document.getElementById('btnSalvarScannerLog')?.addEventListener('click', salvar);
    document.getElementById('btnCancelarScannerLog')?.addEventListener('click', () => Modal.close('modalScannerLog'));
    document.getElementById('modalScannerLogClose')?.addEventListener('click', () => Modal.close('modalScannerLog'));

    document.getElementById('btnNovaScannerManut')?.addEventListener('click', () => abrirModalManut(null));
    document.getElementById('btnSalvarScannerManut')?.addEventListener('click', salvarManut);
    document.getElementById('btnCancelarScannerManut')?.addEventListener('click', () => Modal.close('modalScannerManut'));
    document.getElementById('modalScannerManutClose')?.addEventListener('click', () => Modal.close('modalScannerManut'));

    document.getElementById('btnNovoScannerAgend')?.addEventListener('click', () => abrirModalAgend(null));
    document.getElementById('btnSalvarScannerAgend')?.addEventListener('click', salvarAgend);
    document.getElementById('btnCancelarScannerAgend')?.addEventListener('click', () => Modal.close('modalScannerAgend'));
    document.getElementById('modalScannerAgendClose')?.addEventListener('click', () => Modal.close('modalScannerAgend'));
  }

  document.addEventListener('DOMContentLoaded', init);

  // Re-renderiza ao trocar o idioma
  document.addEventListener('zeiss:langchange', () => load());

  window.ScannersModule = { load, selectScanner, abrirModalRetirada, registrarRetorno, editar, excluir, editarManut, excluirManut, editarAgend, excluirAgend };
})();
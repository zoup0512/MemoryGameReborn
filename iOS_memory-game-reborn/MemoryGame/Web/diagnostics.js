import { getEndpoint, getUserId, socketIdentity } from './account/session.js';
import { state, save } from './store.js';

const week = 7 * 86400000;
const maxBytes = 192 * 1024;
const uuid = /^[\da-f]{8}-(?:[\da-f]{4}-){3}[\da-f]{12}$/i;
const events = {
  ws_connect: 'ws_connect', ws_connected: 'ws_connected', ws_close: 'ws_close',
  ws_error: 'ws_error', match_found: 'match_create', match_cancelled: 'match_cancelled',
  round_start: 'game_launch', round_complete: 'round_complete', round_end: 'game_round_finished',
  match_end: 'match_end', resign: 'resign_send', party_round_ready: 'game_launch',
  party_complete: 'round_complete', party_leave: 'exit_confirm'
};

function owner() {
  const id = getUserId();
  return id && getEndpoint() + '#' + id;
}

// Keep only protocol identifiers. Never serialize a socket payload, including an error.
export function recordDiagnostic(type, data = {}, matchId = data?.matchId) {
  if (typeof type !== 'string' || !Object.hasOwn(events, type)) return;
  const account = owner();
  if (!account) return;
  if (state.diagnostics?.owner !== account) state.diagnostics = { owner: account, rows: [] };
  const log = state.diagnostics;
  const row = { ts: Date.now(), event: events[type] };
  if (typeof matchId === 'string' && (uuid.test(matchId) || /^[\da-f]{12}$/i.test(matchId))) row.matchId = matchId;
  const round = data?.round ?? data?.roundIndex;
  if (Number.isInteger(round) && round >= 0 && round < 100) row.round = round;
  const game = data?.gameId;
  if ((typeof game === 'string' || Number.isInteger(game)) && /^\d{1,3}$/.test(game)) row.gameId = Number(game);
  log.rows.push(row);
  log.rows = log.rows.filter(item => item.ts >= row.ts - week).slice(-1024);
  if (log.pending?.startedAt < row.ts - week) delete log.pending;
  save();
}

function destination() {
  const endpoint = getEndpoint();
  if (endpoint === 'ws://124.220.35.87:8091/ws') return 'https://www.razor123.site';
  if (endpoint.startsWith('wss://')) return 'https://' + new URL(endpoint).host;
}

async function snapshot(bridge, rows) {
  const { appVersion, uploadId } = await bridge.postMessage({ action: 'diagnosticInfo' });
  const times = rows.map(row => row.ts);
  return {
    schemaVersion: 1, uploadId, appVersion, buildTime: '',
    startedAt: Math.min(...times), endedAt: Math.max(...times),
    matchId: rows.slice().reverse().find(row => row.matchId)?.matchId,
    content: rows.map(row => JSON.stringify(row)).join('\n') + '\n'
  };
}

const done = { label: '知道了', primary: true };
let busy = false;

export async function openDiagnostics(ui) {
  if (busy) return;
  const bridge = window.webkit?.messageHandlers?.network;
  const server = destination();
  const log = state.diagnostics;
  if (!bridge || !server || !owner()) {
    return ui.modal('上传诊断日志', '请先进入在线大厅建立游客身份或登录账号。', [done]);
  }
  const cutoff = Date.now() - week;
  const rows = log?.owner === owner() ? log.rows.filter(row => row.ts >= cutoff) : [];
  if (!rows.length) return ui.modal('上传诊断日志', '最近 7 天暂无在线对局记录。', [done]);
  busy = true;
  try {
    const retry = log.pending?.startedAt >= cutoff;
    const report = retry ? log.pending : await snapshot(bridge, rows);
    const body = JSON.stringify(report);
    const encoder = new TextEncoder();
    const bytes = encoder.encode(report.content).length;
    if (owner() !== log.owner || bytes > maxBytes || encoder.encode(body).length > 256 * 1024) {
      throw new Error();
    }
    const date = ts => new Date(ts).toLocaleString('zh-CN');
    const text = [
      '用于排查断线和回合切换问题。包含连接状态、对局编号、回合和游戏编号。',
      date(report.startedAt) + ' 至 ' + date(report.endedAt),
      '日志大小 ' + (bytes / 1024).toFixed(1) + ' KiB',
      '上传至 ' + server
    ];
    if (retry) text.push('将重试上次的报告。取消后可重新准备最新日志。');
    ui.modal('上传诊断日志', text.join('\n'), [
      { label: '取消', action: () => { if (retry) { delete log.pending; save(); } } },
      { label: '确认上传', primary: true, action: () => upload(ui, bridge, server, log, report, body) }
    ]);
  } catch {
    ui.modal('无法准备日志', '请重新打开诊断页面。', [done]);
  } finally {
    busy = false;
  }
}

async function upload(ui, bridge, server, log, report, body) {
  if (busy) return;
  busy = true;
  ui.modal('上传诊断日志', '正在上传…');
  try {
    if (log.owner !== owner() || log !== state.diagnostics) throw new Error();
    log.pending = report;
    if (!await save()) throw new Error();
    const { token, userId } = await socketIdentity();
    if (!token || userId !== getUserId() || log.owner !== owner()) throw new Error();
    const response = await bridge.postMessage({ action: 'request', value: {
      url: server + '/api/v2/diagnostics/uploads', method: 'POST', body,
      headers: { Authorization: 'Bearer ' + token, 'Content-Type': 'application/json' }
    } });
    if (response.status === 429) return ui.modal('上传次数已达上限', '请稍后重试。', [done]);
    const receipt = JSON.parse(response.body);
    if (response.status !== 200 || typeof receipt.id !== 'string' || !uuid.test(receipt.id) ||
        receipt.uploadId !== report.uploadId ||
        !Number.isSafeInteger(receipt.receivedAt) || receipt.receivedAt <= 0 ||
        !Number.isInteger(receipt.bytes) || receipt.bytes <= 0 || receipt.bytes > maxBytes) throw new Error();
    delete log.pending;
    await save();
    ui.modal('上传成功', '反馈问题时请提供报告编号和事发时间。\n' + receipt.id, [
      { label: '分享编号', action: () => ui.share(receipt.id) }, done
    ]);
  } catch {
    ui.modal('上传失败', '请检查登录状态和网络后重试。', [done]);
  } finally {
    busy = false;
  }
}

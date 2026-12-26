import { gameFor } from './lobby.js'

const messages = {
  'lobby not found': '未找到房间，请检查房间码',
  'match in progress': '比赛正在进行，请等本局结束后再加入',
  'already in lobby': '已加入房间，正在同步',
  'host only': '只有房主可以执行此操作',
  'players not ready': '请等待所有成员在线并准备',
  'too many join attempts': '加入次数过多，请稍后再试',
  'history unavailable': '战绩暂时无法读取',
  'server in maintenance': '服务器维护中',
  kicked: '房主已将你移出房间',
  lobby_expired: '房间已过期',
  disconnect_timeout: '断线超时，已离开房间',
  not_enough_players: '参赛人数不足，比赛中断',
  loading_failed: '按时加载的玩家不足两人'
}

const roundKey = s => [s.lobbyId, s.matchId, s.roundIndex].join('/')
const points = value => value / 2

// Only party_state owns the roster, timing and scores. A party_ack is a receipt.
export function createParty(ui, send, redraw, getUser) {
  const { el, button } = ui
  const self = () => getUser()?.userId
  const note = text => el('p', 'party-note', text)
  const heading = text => el('h3', 'party-title', text)
  const historyButton = () => button('亲友赛战绩', () => command('party_history'))
  const retired = new Set()
  let state, final, pending, syncRequest, ticker
  let serial = 0
  let readyKey, playingKey, completedKey
  let receivedAt = 0

  function command(type, payload = {}) {
    const rid = 'party-' + (++serial)
    send(type, payload, rid)
    return rid
  }

  function enter(type, payload) {
    if (state || pending) return
    if (type === 'party_join' && payload.code.length === 4) {
      send('room_join', payload)
      return
    }
    pending = { type, rid: command(type, payload) }
    redraw()
  }

  function sync() {
    syncRequest = { rid: command('party_sync'), pending, lobby: state?.lobbyId }
    if (pending?.type === 'party_leave') pending.rid = command('party_leave', pending.payload)
    if (state?.phase === 'LOADING' && readyKey === roundKey(state) && !pending) {
      command('party_round_ready', scope(state))
    }
  }

  function scope({ lobbyId, matchId, roundIndex }) {
    return { lobbyId, matchId, roundIndex }
  }

  function endPlay() {
    clearInterval(ticker)
    if (playingKey) {
      playingKey = null
      ui.endOnlineRound()
    }
  }

  function leave() {
    endPlay()
    if (!state || pending) return
    const payload = { lobbyId: state.lobbyId, matchId: state.matchId }
    pending = { type: 'party_leave', payload, rid: command('party_leave', payload) }
  }

  function now() {
    return state.serverTime + performance.now() - receivedAt
  }

  function startRound(s, gameInfo, round, key) {
    const duration = Math.min(round.durationMs, s.deadlineAt - now()) / 1000
    if (duration <= 0) return
    playingKey = key
    let reported = 0
    ui.closeModal()
    ui.play(gameInfo.id, {
      mode: 'online', seed: round.seed, level: 1, duration, rival: '对手最高分',
      onMove({ level, correct }) {
        if (key !== playingKey || level <= reported || now() >= s.deadlineAt) return
        reported = level
        command('party_level', { ...scope(s), level, success: correct })
      },
      onFinish({ abandoned }) {
        if (key !== playingKey) return
        playingKey = null
        completedKey = key
        if (abandoned) leave()
        else command('party_complete', scope(s))
        redraw()
      }
    })
  }

  function updateRound(s) {
    const key = roundKey(s)
    const me = s.participants.find(p => p.playerId === self())
    const round = s.rounds[s.roundIndex]
    const info = gameFor(round)
    if (playingKey && (playingKey !== key || s.phase !== 'PLAYING' || !me?.roundEligible)) endPlay()
    if (!info || !me || me.withdrawn || pending) return
    if (s.phase === 'LOADING' && readyKey !== key) {
      readyKey = key
      command('party_round_ready', scope(s))
    }
    // A fresh process joining mid-round can spectate, but may not replay the seed.
    if (s.phase !== 'PLAYING' || !me.roundEligible || key !== readyKey || key === completedKey) return
    if (!playingKey) startRound(s, info, round, key)
    if (playingKey) {
      const high = s.participants.reduce((best, p) =>
        p.playerId === self() || p.withdrawn ? best : Math.max(best, p.score), 0)
      ui.updateRival(high)
    }
  }

  function handle(type, data, rid) {
    if (type === 'party_ack') return true
    if (type === 'party_history') {
      showHistory(data.matches)
      return true
    }
    const synced = rid && rid === syncRequest?.rid
    const direct = pending && (rid === pending.rid || (synced && pending === syncRequest.pending))
    if (type === 'error') {
      if (!rid?.startsWith('party-')) return false
      if (rid === pending?.rid) pending = null
      ui.toast(messages[data.message] || '亲友赛操作未完成，请同步房间后重试')
      if (['already in lobby', 'stale lobby', 'stale match'].includes(data.message)) sync()
    } else if (type === 'party_left') {
      if (data.lobbyId ? state?.lobbyId !== data.lobbyId : !synced || syncRequest.lobby !== state?.lobbyId) return true
      if (!state && !direct) return true
      if (state) retired.add(state.lobbyId)
      endPlay()
      state = final = pending = readyKey = completedKey = null
      if (messages[data.reason]) ui.toast(messages[data.reason])
    } else if (type === 'party_state') {
      if (!data.lobbyId || !data.members?.some(p => p.playerId === self())) return true
      if (state && (data.lobbyId !== state.lobbyId || data.stateVersion <= state.stateVersion)) return true
      if (retired.has(data.lobbyId) && !(direct && pending.type === 'party_join')) return true
      retired.delete(data.lobbyId)
      if (pending?.type !== 'party_leave') pending = null
      state = data
      receivedAt = performance.now()
      if (data.phase === 'FINISHED') final = data
      else if (data.phase !== 'LOBBY') final = null
      updateRound(data)
      if (playingKey) return true
    } else return false
    redraw()
    return true
  }

  function createDialog() {
    const body = el('div', 'party')
    body.append(note('同题限时比赛。每轮按名次获得积分，同分平分，零分不得积分。'))
    const choices = el('div', 'party-actions')
    let count = 5
    function select(value) {
      count = value
      choices.replaceChildren(...[3, 5].map(n =>
        button(n + ' 轮', () => select(n), n === count ? 'btn primary' : 'btn')))
    }
    select(count)
    body.append(choices)
    ui.modal('选择赛制', body, [
      { label: '取消' },
      { label: '创建房间', primary: true, action: () => enter('party_create', { roundCount: count }) }
    ])
  }

  function joinDialog() {
    const body = el('div', 'party')
    const input = el('input', 'party-code')
    input.inputMode = 'numeric'
    input.maxLength = 6
    input.placeholder = '输入房间码'
    input.setAttribute('aria-label', '房间码')
    body.append(input, note('新房间使用 6 位码，旧版双人房使用 4 位码。'))
    ui.modal('加入房间', body, [
      { label: '取消' },
      { label: '加入', primary: true, action() {
        const code = input.value.trim()
        if (!/^\d{4}(\d{2})?$/.test(code)) return ui.toast('请输入 6 位或 4 位数字')
        enter('party_join', { code })
      } }
    ])
    input.focus()
  }

  function confirmAction(title, detail, action) {
    ui.modal(title, note(detail), [{ label: '取消' }, { label: '确认', primary: true, action }])
  }

  function lobby(box, s) {
    const host = s.hostId === self()
    const row = el('div', 'party-row')
    const info = el('div', 'party-person')
    info.append(note(s.members.length + ' 人 · ' + s.roundCount + ' 轮'), el('strong', 'party-number', s.code))
    row.append(info, button('分享房间码', () => ui.share(s.code)))
    box.append(row)
    if (host) {
      const count = s.roundCount === 3 ? 5 : 3
      box.append(button('切换为 ' + count + ' 轮', () => command('party_config', { lobbyId: s.lobbyId, roundCount: count })))
    }
    for (const member of s.members) {
      const player = el('div', 'party-row')
      const profile = el('div', 'party-person')
      const role = member.playerId === s.hostId ? '房主' : member.ready ? '已准备' : '未准备'
      const avatar = el('img', 'party-avatar')
      const asset = /^avatar_([1-9]|1[0-2])$/.test(member.avatarValue) ? member.avatarValue : 'avatar_1'
      avatar.src = 'account/' + asset + '.svg'
      avatar.alt = ''
      profile.append(el('strong', '', member.nickname), note(member.connected ? role : role + ' · 断线'))
      player.append(avatar, profile)
      if (host && member.playerId !== self()) {
        const act = (label, type) => button(label, () => confirmAction(label, member.nickname,
          () => command(type, { lobbyId: s.lobbyId, playerId: member.playerId })), 'party-link')
        if (member.connected) player.append(act('转让房主', 'party_transfer'))
        player.append(act('移出', 'party_kick'))
      }
      box.append(player)
    }
    if (host) {
      const canStart = s.members.length >= 2 && s.members.every(m => m.connected && (m.playerId === self() || m.ready))
      const start = button('开始比赛', () => command('party_start', { lobbyId: s.lobbyId }), canStart ? 'btn primary' : 'btn')
      start.disabled = !canStart
      box.append(start)
      if (start.disabled) box.append(note('至少 2 人在线，所有非房主成员准备后可开始。'))
    } else {
      const me = s.members.find(m => m.playerId === self())
      box.append(button(me.ready ? '取消准备' : '准备', () =>
        command('party_ready', { lobbyId: s.lobbyId, ready: !me.ready }), 'btn primary'))
    }
  }

  function standings(box, s) {
    box.append(heading('全员排行榜'))
    const players = [...s.participants].sort((a, b) => a.withdrawn - b.withdrawn ||
      b.points2 - a.points2 || b.firstPlaces - a.firstPlaces || b.score - a.score)
    const names = new Map()
    for (const p of players) {
      const name = p.nickname + (p.playerId === self() ? '（我）' : '')
      names.set(p.playerId, name)
      const status = p.withdrawn ? ' · 弃赛' : p.connected ? '' : ' · 断线'
      const row = el('div', 'party-row')
      const profile = el('div', 'party-person')
      profile.append(el('strong', '', name + status), note('本轮 ' + p.score + ' 分 · 第一名 ' + p.firstPlaces + ' 次'))
      row.append(el('span', 'party-rank', String(p.rank || '—')), profile, el('b', '', points(p.points2) + ' 积分'))
      box.append(row)
    }
    for (const result of s.results) {
      if (s.phase !== 'FINISHED' && result.roundIndex !== s.roundIndex) continue
      const details = el('details', 'party-detail')
      details.append(el('summary', '', '第 ' + (result.roundIndex + 1) + ' 轮 · ' + gameFor(result)?.name))
      for (const p of result.entries) {
        const line = p.eligible ? '第 ' + p.rank + ' 名 · ' + p.score + ' 分 · +' + points(p.points2) + ' 积分' : '未取得本轮资格'
        details.append(note(names.get(p.playerId) + ' · ' + line))
      }
      box.append(details)
    }
  }

  function showHistory(matches) {
    const body = el('div', 'party')
    if (!matches.length) body.append(note('暂无亲友赛记录'))
    for (const match of matches) {
      const result = match.status === 'COMPLETED' ? '第 ' + match.rank + ' 名' : '比赛中断'
      body.append(heading(match.participantCount + ' 人 · ' + match.roundCount + ' 轮 · ' + result),
        note('累计 ' + points(match.points2) + ' 积分 · 第一名 ' + match.firstPlaces + ' 次'),
        note(new Date(match.ts).toLocaleString('zh-CN')))
    }
    ui.modal('亲友赛战绩', body, [{ label: '关闭', primary: true }])
  }

  function playing(box, s) {
    const info = gameFor(s.rounds[s.roundIndex])
    const next = gameFor(s.rounds[s.roundIndex + 1])
    const caption = { LOADING: '正在等待成员加载', COUNTDOWN: '即将开始', PLAYING: '本轮进行中',
      ROUND_RESULT: '下一轮 · ' + next?.name }
    box.append(heading('第 ' + (s.roundIndex + 1) + '/' + s.roundCount + ' 轮 · ' + (info?.name || '未知游戏')))
    const time = el('div', 'party-countdown')
    const update = () => {
      const remaining = Math.max(0, Math.ceil((s.phaseDeadlineAt - now()) / 1000))
      time.textContent = caption[s.phase] + '　' + remaining + ' 秒'
      if (!remaining) clearInterval(ticker)
    }
    ticker = setInterval(update, 250)
    update()
    box.append(time)
    if (s.phase === 'PLAYING' && !playingKey) box.append(note('等待本轮结算，下一轮将自动加载。'))
    standings(box, s)
  }

  function render(root) {
    clearInterval(ticker)
    const box = el('section', 'card party')
    root.append(box)
    if (pending) {
      box.append(note(pending.type === 'party_leave' ? '正在离开房间…' : '正在等待服务器确认…'),
        button('同步房间', sync))
      return
    }
    if (!state) {
      const actions = el('div', 'party-actions')
      actions.append(button('创建房间', createDialog, 'btn primary'), button('加入房间', joinDialog))
      box.append(heading('亲友赛'), note('2 人起赛，同题限时。免费参赛，排位分保持不变。'), actions, historyButton())
      return
    }
    if (final || state.phase === 'FINISHED') {
      const result = final || state
      box.append(heading(result.status === 'COMPLETED' ? '最终结果' : messages[result.reason] || '比赛中断'))
      standings(box, result)
      box.append(button('回原房间', () => {
        final = null
        if (state.phase === 'FINISHED') command('party_return', { lobbyId: state.lobbyId, matchId: state.matchId })
        else redraw()
      }, 'btn primary'), historyButton())
    } else if (state.phase === 'LOBBY') lobby(box, state)
    else playing(box, state)
    box.append(button('离开房间', () => confirmAction('离开房间', '比赛中离开将弃赛，保留已完成轮次的积分。', () => {
      leave()
      redraw()
    }), 'party-link party-leave'))
  }

  return { render, handle, sync, active: () => Boolean(state || pending), leave }
}

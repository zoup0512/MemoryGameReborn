import { connect, errorText } from './online/socket.js'
import { createLobby, gameFor } from './online/lobby.js'
import { createParty } from './online/party.js'

export { onlineProfile } from './online/socket.js'

let selected = 0

export function showOnline(root, ui, destination) {
    const { button, el, toast } = ui
    const page = el('div', 'pk-page')
    root.replaceChildren(page)
    let closed = false
    let session
    let user
    let message
    let connecting
    let retryTimer
    let retries = 0
    let pending
    let match
    let deadline
    let touch
    const party = createParty(ui, send, redraw, () => user)
    const lobby = createLobby(ui, {
        select, ranked, practice, accept, resign, reset,
        confirmExit: () => confirmExit(resign),
        top: () => send('top_request'),
        history: mode => send('history_request', { mode })
    })

    function redraw() {
        if (closed) return
        page.replaceChildren()
        if (message) {
            const card = el('div', 'pk-status')
            card.append(el('div', 'pk-note', message))
            if (!connecting) card.append(button('重新连接', start))
            if (busy()) page.append(card)
            else lobby.home(page, user, selected, party, card)
        } else if (pending) {
            const card = el('section', 'card pk-card')
            card.append(el('div', 'pk-heading', pending.label), button('取消', cancel))
            page.append(card)
        } else if (match) {
            lobby.matchCard(page, match)
        } else if (party.active()) {
            party.render(page)
        } else {
            lobby.home(page, user, selected, party)
        }
    }

    function busy() {
        return pending || (match && !match.result) || party.active()
    }

    function select(index) {
        if (busy() || index < 0 || index > 2 || index === selected) return
        selected = index
        match = null
        root.scrollTop = 0
        redraw()
    }

    page.addEventListener('touchstart', event => {
        touch = event.touches[0]
    }, { passive: true })
    page.addEventListener('touchend', event => {
        if (!touch || match) return
        const end = event.changedTouches[0]
        const dx = end.clientX - touch.clientX
        const dy = end.clientY - touch.clientY
        if (Math.abs(dx) > 55 && Math.abs(dx) > Math.abs(dy) * 1.6) select(selected - Math.sign(dx))
        touch = null
    }, { passive: true })

    function start() {
        if (closed) return
        clearTimeout(retryTimer)
        connecting = true
        message = retries ? '正在恢复对战连接…' : '正在连接服务器…'
        redraw()
        session = connect(receive, disconnected)
    }

    function disconnected(reason, retry) {
        if (closed) return
        connecting = false
        if (retry && busy() && retries < 4) {
            connecting = true
            retryTimer = setTimeout(start, 1000 * ++retries)
            message = '连接中断，正在重试…'
        } else {
            clearTimeout(deadline)
            if (match?.playing) ui.endOnlineRound()
            if (party.active()) party.leave()
            pending = null
            match = null
            message = reason
        }
        redraw()
    }

    function authorized(data) {
        connecting = false
        retries = 0
        message = ''
        user = data
        ui.refreshWallet()
        if (party.active()) {
            party.sync()
        } else if (match?.leaving) {
            resign()
        } else if (match?.accepted && !match.round) {
            accept()
        } else if (pending?.mode === 'RANKED') {
            send('match_join')
        } else if (pending) {
            pending = null
            toast('连接已恢复，请重新发起对战')
        }
        redraw()
        if (destination === 'ranking') send('top_request')
        if (destination === 'history') send('history_request')
        destination = null
    }

    function send(type, data, rid) {
        if (type === 'room_join') {
            queue('FRIEND', '正在加入双人房间…')
        }
        return session.send(type, data, rid)
    }

    function queue(mode, label, difficulty) {
        match = null
        pending = { mode, label, difficulty }
        redraw()
        clearTimeout(deadline)
        deadline = setTimeout(() => {
            if (!pending) return
            cancel()
            toast('对战请求超时，请重试')
        }, 10000)
    }

    function ranked() {
        if (busy()) return
        if (user.balance < user.entryFee) return toast('在线金币不足，可先前往练习场')
        queue('RANKED', '正在匹配对手…')
        send('match_join')
    }

    function practice(difficulty) {
        if (busy()) return
        queue('PRACTICE', '正在准备练习…', difficulty)
        send('bot_match_request', { difficulty })
    }

    function cancel() {
        if (pending?.mode === 'RANKED') send('match_cancel')
        if (pending?.mode === 'FRIEND') send('room_cancel')
        reset()
    }

    function reset() {
        clearTimeout(deadline)
        if (match?.playing) ui.endOnlineRound()
        pending = null
        match = null
        redraw()
    }

    function paired(data) {
        if (!pending || (data.mode && data.mode !== pending.mode)) return
        clearTimeout(deadline)
        const mode = pending.mode
        const fee = mode === 'PRACTICE' ? 0 : user.entryFee
        if (!data.opponent.tier) data.opponent.tier = pending.difficulty
        match = { ...data, mode, fee, round: 0, ended: 0 }
        pending = null
        user.balance = Math.max(0, user.balance - fee)
        ui.refreshWallet()
        root.scrollTop = 0
        redraw()
        // Server normally cancels an unaccepted match after 30s.
        deadline = setTimeout(() => {
            if (match && !match.round) resign()
        }, 40000)
    }

    function accept() {
        match.accepted = true
        match.status = '等待对手确认…'
        send('match_start', { prepareRounds: match.mode === 'PRACTICE' })
        redraw()
    }

    function confirmExit(leave) {
        const text = party.active() ? '退出当前亲友赛房间？' :
            match?.round ? '现在退出将判负。' : '取消当前对战？'
        ui.modal('退出对战', el('p', '', text),
            [{ label: '继续对战' }, { label: '退出', action: leave, primary: true }])
    }

    function resign() {
        if (!match || match.result) return
        clearTimeout(deadline)
        match.leaving = true
        match.status = '正在退出对战…'
        send('resign', { matchId: match.matchId })
        redraw()
        deadline = setTimeout(() => {
            // A resign receipt only frees the seat. Refresh the authoritative wallet
            // if the following terminal settlement was lost in transit.
            session.close()
            match = null
            start()
        }, 12000)
    }

    function startRound(data) {
        const { round, durationMs } = data
        const plan = match.rounds[round - 1]
        if (!plan || round <= match.ended || match.leaving || round < match.round) return
        if (match.round === round && match.playing) return
        if (match.round === round && match.finished) {
            send('round_complete', { round, score: match.finished.score })
            return
        }
        clearTimeout(deadline)
        match.round = round
        match.finished = null
        const game = gameFor(plan)
        if (!game || String(plan.gameId) !== String(data.gameId)) return resign()
        if (data.preparing) {
            match.status = '第 ' + round + ' 轮 · ' + game.name
            redraw()
            deadline = setTimeout(() => send('round_ready', { matchId: match.matchId, round }), 1500)
            return
        }
        if (match.playing) ui.endOnlineRound()
        match.playing = true
        const owner = match
        let lastLevel = 0
        const current = () => !closed && match === owner && match.round === round && match.playing
        ui.play(game.id, {
            mode: 'online', seed: plan.seed, level: 1, duration: durationMs / 1000,
            rival: match.opponent.nickname, startingScore: match.totals?.myScore ?? 0,
            onMove({ correct, level, score }) {
                if (!current() || !correct || level <= lastLevel) return
                lastLevel = level
                send('level_win', { round, level, score })
            },
            onFinish({ abandoned, score }) {
                if (!current()) return
                match.playing = false
                if (abandoned) return resign()
                match.finished = { score }
                match.status = '本轮结束，等待对手…'
                send('round_complete', { round, score })
                redraw()
            }
        })
        if (match.totals) ui.updateRival(match.totals.oppScore)
    }

    function endRound(data) {
        if (data.round < match.round || match.leaving) return
        clearTimeout(deadline)
        if (match.playing) ui.endOnlineRound()
        match.playing = false
        match.ended = match.round = data.round
        match.totals = data
        const next = gameFor(match.rounds[data.round])
        match.status = next ? '下一轮 · ' + next.name : '正在结算…'
        redraw()
    }

    function settle(result) {
        clearTimeout(deadline)
        if (match.playing) ui.endOnlineRound()
        match.playing = false
        match.result = result
        for (const key of ['balance', 'elo', 'modeStats', 'practiceStreak']) {
            if (result[key] != null) user[key] = result[key]
        }
        ui.refreshWallet()
        root.scrollTop = 0
        redraw()
    }

    function receive(type, data, rid) {
        if (type === 'auth_ok') return authorized(data)
        if (type.startsWith('party_') || (type === 'error' && (party.active() || rid?.startsWith('party-')))) {
            if (type === 'party_state') selected = 2
            if (party.handle(type, data, rid) || type !== 'error') return
        }
        if (type === 'error') {
            if (pending) reset()
            return toast(errorText(data))
        }
        if (type === 'top_response' || type === 'history_response') {
            if (!busy()) lobby.records(data)
            return
        }
        if (type === 'match_queued' && pending?.mode === 'RANKED') clearTimeout(deadline)
        if (type === 'match_found') return paired(data)
        if (type === 'match_cancelled' && pending && !data.matchId) return reset()
        if (!match || match.result || (data.matchId && data.matchId !== match.matchId)) return
        switch (type) {
            case 'match_cancelled': {
                const retry = match.mode === 'RANKED' && match.accepted && !match.leaving
                user.balance += match.fee
                ui.refreshWallet()
                reset()
                if (retry) ranked()
                toast(retry ? '对手未确认，正在重新匹配' : '对战已取消')
                break
            }
            case 'opponent_start':
                match.status = '双方已就绪，即将开始…'
                redraw()
                break
            case 'round_start': startRound(data); break
            case 'round_end': endRound(data); break
            case 'opponent_score':
                if (match.playing && data.round === match.round) ui.updateRival(data.score)
                break
            case 'opponent_disconnected': toast('对手暂时离线'); break
            case 'opponent_reconnected': toast('对手已重连'); break
            case 'match_end': settle(data); break
        }
    }

    function cleanup() {
        if (closed) return
        closed = true
        clearTimeout(deadline)
        clearTimeout(retryTimer)
        if (party.active()) party.leave()
        if (pending) cancel()
        if (match && !match.result) send('resign', { matchId: match.matchId })
        if (match?.playing) ui.endOnlineRound()
        session.close()
    }
    cleanup.canLeave = go => {
        if (party.active() || (match && !match.result)) confirmExit(go)
        else go()
    }
    start()
    return cleanup
}

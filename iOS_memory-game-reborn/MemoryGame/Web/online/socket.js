import { socketIdentity, saveSocketIdentity } from '../account.js'
import { recordDiagnostic } from '../diagnostics.js'

let current
let profile
let sequence = 0
let draining

export function onlineProfile() {
    if (!profile) return null
    return {
        name: profile.nickname,
        avatar: profile.avatarValue,
        coins: profile.balance,
        rating: profile.elo
    }
}

globalThis.addEventListener?.('accountchange', () => {
    profile = null
    current?.close('账号已切换')
})

const errors = {
    400: '请求内容无效',
    401: '身份已过期，请在账号中心重新登录',
    402: '在线金币不足',
    403: '账号暂无对战权限',
    404: '找不到这个房间',
    409: '当前已有对局或房间，请稍后再试',
    429: '操作过于频繁，请稍后再试',
    503: '服务器维护中'
}

export function errorText(data) {
    return errors[data.code] || '服务器暂时无法处理请求'
}

export function connect(receive, disconnected) {
    // Native owns one socket. A lobby can supersede an unfinished daily request.
    current?.close('对战期间请稍后查看排行榜')
    const bridge = window.webkit?.messageHandlers?.network
    const id = Date.now() + '-' + (++sequence)
    let authenticated = false
    let refreshed = false
    let matchId
    let lastReply
    let heartbeat
    let queue = Promise.resolve()
    const session = { send, close }
    current = session
    const timeout = setTimeout(() => close('连接超时', true), 15000)

    function close(reason, retry = false) {
        if (current !== session) return
        current = null
        clearTimeout(timeout)
        clearInterval(heartbeat)
        window.removeEventListener('socket', listen)
        if (!authenticated || profile) recordDiagnostic(retry ? 'ws_error' : 'ws_close', {}, matchId)
        draining = bridge?.postMessage({ action: 'close', id }).catch(() => {})
        if (reason) disconnected(reason, retry)
    }

    function send(t, d = {}, rid) {
        if (current !== session) return false
        if (!authenticated && t !== 'register' && t !== 'auth') return false
        const value = JSON.stringify({ v: 1, t, d, rid })
        recordDiagnostic(t, d, d?.matchId ?? matchId)
        bridge.postMessage({ action: 'send', id, value }).catch(() => close('连接已断开', true))
        return true
    }

    async function authorize() {
        try {
            const { token, uuid } = await socketIdentity(refreshed)
            if (token) send('auth', { token })
            else if (uuid && !refreshed) send('register', { uuid, balance: 0 })
            else close(errors[401])
        } catch (error) {
            close(error.message || errors[401])
        }
    }

    async function process({ type, data }) {
        if (current !== session) return
        if (type === 'close' && data === 'session_replaced') return close('账号已在其他设备上线')
        if (type === 'close' || type === 'error') return close('连接已断开', true)
        if (type === 'open') return authorize()
        if (type !== 'message') return
        // Match and party seeds are signed 64-bit integers on the wire.
        const frame = JSON.parse(data.replace(/("seed"\s*:\s*)(-?\d+)/g, '$1"$2"'))
        if (frame.v !== 1) return close('在线协议版本不匹配')
        lastReply = Date.now()
        const { t, d = {}, rid } = frame
        if (t === 'session_replaced') return close('账号已在其他设备上线')
        if (t === 'pong') return
        if (!authenticated) {
            if (t === 'error') {
                if (d.code !== 401 || refreshed) return close(errorText(d))
                refreshed = true
                return authorize()
            }
            if (t !== 'auth_ok' || !d.userId) return
            await saveSocketIdentity(d)
            if (current !== session) return
            const { token, ...user } = d
            profile = user
            authenticated = true
            recordDiagnostic('ws_connected')
            clearTimeout(timeout)
            heartbeat = setInterval(() => {
                if (Date.now() - lastReply > 30000) close('连接超时', true)
                else send('ping', { ts: Date.now() })
            }, 10000)
            receive(t, user)
        } else {
            if (t === 'match_found' || t === 'round_start') matchId = d.matchId
            recordDiagnostic(t, d, d?.matchId ?? matchId)
            if (t === 'match_end' || t === 'match_cancelled') matchId = undefined
            receive(t, d, rid)
        }
    }

    function listen(event) {
        if (event.detail.id && event.detail.id !== id) return
        // Reconnect frames can arrive before the Keychain write for auth_ok resolves.
        queue = queue.then(() => process(event.detail)).catch(() => close('无法载入在线身份或对局数据'))
    }

    async function open() {
        if (!bridge) return close('请在 iOS 应用内连接对战服务')
        await draining
        if (current !== session) return
        const endpoint = await bridge.postMessage({ action: 'endpoint' })
        if (current !== session) return
        recordDiagnostic('ws_connect')
        await bridge.postMessage({ action: 'connect', id, value: endpoint })
    }

    window.addEventListener('socket', listen)
    Promise.resolve().then(open).catch(() => close('无法连接服务器', true))
    return session
}

export function dailyBoard(day, scores = null, owner = null) {
    if (current) return Promise.reject(new Error('请稍后查看排行榜'))
    const rid = 'daily-' + Date.now()
    return new Promise((resolve, reject) => {
        const session = connect(receive, fail)
        const timer = setTimeout(() => fail('排行榜请求超时'), 15000)
        function fail(reason) {
            clearTimeout(timer)
            session.close()
            reject(new Error(reason))
        }
        function receive(t, d, id) {
            if (t === 'auth_ok') {
                if (!d.dailyRanking) return fail('服务器暂未开放每日排行')
                if ((owner && String(owner) !== String(d.userId)) ||
                    (scores && !owner && d.accountType !== 'GUEST')) return fail('账号已切换')
                if (scores) {
                    const { memory, schulte, colors } = scores
                    session.send('daily_submit', { day, memory, schulte, colors }, rid)
                } else {
                    session.send('daily_ranking', { day }, rid)
                }
            } else if (id === rid) {
                if (t === 'error') return fail(errorText(d))
                if (t !== 'daily_board' || d.day !== day || (scores && !d.mine)) {
                    return fail('排行榜数据无效')
                }
                clearTimeout(timer)
                session.close()
                resolve(d)
            }
        }
    })
}

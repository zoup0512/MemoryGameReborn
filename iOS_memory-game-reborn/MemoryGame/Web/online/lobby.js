import { GAMES } from '../core/GameCatalog.js'
import { dailyTrial, owned } from '../progress.js'

const titles = ['排位赛', '练习场', '亲友赛']
const modes = ['RANKED', 'PRACTICE', 'FRIEND']
const tiers = { BRONZE: '青铜', SILVER: '白银', GOLD: '黄金', DIAMOND: '钻石', MASTER: '大师' }
const results = { W: '胜利', L: '失败', D: '平局' }

function signed(value) {
    return value > 0 ? '+' + value : String(value)
}

export function gameFor(desc) {
    return GAMES.find(game => game.id === Number(desc?.gameId) + 1)
}

function practiceFocus(state, plan, scores = []) {
    let best
    scores.forEach((score, i) => {
        const gap = score.opp - score.me
        if (score.me < 0 || gap <= (best?.gap ?? 0)) return
        const game = gameFor(plan[i])
        if (game && (owned(state, game.id) || dailyTrial(state) === game.id)) best = { gap, game }
    })
    return best
}

export function createLobby(ui, actions) {
    const { el, button } = ui
    const primary = (text, action) => button(text, action, 'btn primary')
    const note = text => el('div', 'pk-note', text)
    const heading = text => el('h2', 'pk-heading', text)

    function navigation(selected) {
        const bar = el('div', 'pk-tabs')
        titles.forEach((text, index) => {
            const control = button(text, () => actions.select(index), 'pk-tab')
            control.setAttribute('aria-pressed', String(index === selected))
            bar.append(control)
        })
        return bar
    }

    function stats(data) {
        if (!data) return note('暂无分模式战绩')
        const { wins, losses, draws } = data
        const played = wins + losses + draws
        const rate = played ? Math.round(wins * 100 / played) : 0
        const row = el('div', 'pk-stats')
        const fields = { 胜: wins, 负: losses, 平: draws, 胜率: rate + '%' }
        for (const [label, value] of Object.entries(fields)) {
            const field = el('div')
            field.append(el('strong', '', String(value)), note(label))
            row.append(field)
        }
        return row
    }

    function practiceButtons(panel, user) {
        const streak = user.practiceStreak > 1 ? ' · ' + user.practiceStreak + ' 连胜' : ''
        panel.append(heading('练习场'), note('免费练习 · 不影响排位分' + streak),
            stats(user.modeStats?.PRACTICE), el('strong', '', '选择对手难度'))
        const list = el('div', 'pk-list')
        for (const tier of user.practiceTiers?.length ? user.practiceTiers : [{ id: 'BRONZE' }]) {
            const row = button('', () => actions.practice(tier.id), 'pk-item')
            const meta = tier.elo ? '对手 ' + tier.elo + ' 分' : '开始练习'
            row.append(el('strong', 'pk-tier ' + tier.id, tiers[tier.id] || tier.id), note(meta))
            if (Number.isFinite(tier.winCoins)) row.append(el('span', '', '胜场 +' + tier.winCoins))
            row.append(el('span', 'pk-next', '›'))
            list.append(row)
        }
        panel.append(list)
    }

    function home(page, user, selected, party, status) {
        page.append(navigation(selected))
        if (status) page.append(status)
        if (selected === 2) {
            party.render(page)
        } else {
            const panel = el('section', 'card pk-card')
            if (!user) {
                const ranked = selected === 0
                panel.append(heading(titles[selected]),
                    note(ranked ? '在快速对决中赢取金币，提升排位分。' : '免费练习 · 不影响排位分'),
                    primary(ranked ? '开始匹配' : '选择对手难度', null))
            } else if (selected === 0) {
                panel.append(heading('排位赛'), note('在快速对决中赢取金币，提升排位分。'),
                    el('div', 'pk-rating', '排位分 ' + user.elo + ' · 第 ' + user.seasonIndex + ' 赛季'),
                    stats(user.modeStats?.RANKED),
                    primary('开始匹配 · ' + user.entryFee + ' 金币', actions.ranked),
                    note('获胜 +' + user.winCoins + ' 金币 · 平局 +' + user.drawCoins + ' 金币'))
            } else {
                practiceButtons(panel, user)
            }
            page.append(panel)
        }
        const links = el('div', 'pk-links')
        links.append(button(selected === 2 ? '双人对战记录' : '对战记录',
            () => actions.history(modes[selected])), button('排位榜', actions.top))
        page.append(links)
        if (status) {
            for (const control of page.querySelectorAll('.btn:not(.pk-status .btn), .pk-item')) {
                control.disabled = true
            }
        }
    }

    function games(plan, scores) {
        const list = el('div', 'pk-list')
        plan.forEach((desc, i) => {
            const game = gameFor(desc)
            if (!game) return
            const row = el('div', 'pk-item')
            const icon = el('img')
            icon.alt = ''
            icon.src = 'media/' + game.thumbnail + '.webp'
            row.append(icon, el('span', 'pk-name', game.name))
            if (scores?.[i]) {
                const { me, opp } = scores[i]
                row.append(el('strong', me > opp ? 'pk-win' : '', String(me)),
                    el('strong', opp > me ? 'pk-win' : '', String(opp)))
            } else {
                row.append(note(Math.ceil(desc.durationMs / 1000) + ' 秒'))
            }
            list.append(row)
        })
        return list
    }

    function matchCard(page, match) {
        const card = el('section', 'card pk-card')
        const { opponent, rounds, accepted, round, status, totals, result, mode } = match
        const tier = tiers[opponent.tier] || ''
        const practice = mode === 'PRACTICE'
        const score = data => el('div', 'pk-score', data.myScore + ' : ' + data.oppScore)
        if (result) {
            card.append(heading(results[result.result]), score(result), note('我  /  ' + opponent.nickname),
                games(rounds, result.rounds),
                el('div', 'pk-rating', '金币 ' + signed(result.coinDelta) + ' · 排位分 ' + signed(result.eloDelta)))
            const focus = practiceFocus(ui.state, rounds, result.rounds)
            if (focus) {
                card.append(button('练习' + focus.game.name + ' · 落后 ' + focus.gap + ' 分', () => {
                    ui.go(0)
                    ui.selectGame(focus.game)
                }))
            }
            if (practice) {
                card.append(primary('同难度再练 · ' + tier, () => actions.practice(opponent.tier)))
            } else if (mode === 'RANKED') {
                card.append(primary('再排一场 · ' + match.fee + ' 金币', actions.ranked))
            }
            card.append(button(practice ? '换难度' : '返回大厅', actions.reset))
        } else if (round || match.leaving) {
            card.append(heading(status))
            if (totals) card.append(score(totals), note('我  /  ' + opponent.nickname))
            if (!match.leaving) card.append(button('退出对战', actions.confirmExit))
        } else {
            card.append(heading(opponent.nickname), note((tier ? tier + ' · ' : '') + opponent.elo + ' 分'),
                games(rounds), accepted ? note(status) : primary('开始对战', actions.accept),
                button('取消对战', actions.resign))
        }
        page.append(card)
    }

    function records({ entries, matches }) {
        const list = el('div', 'pk-list pk-records')
        for (const item of entries || matches || []) {
            const row = el('div', 'pk-item')
            if (entries) {
                row.append(el('strong', 'pk-rank', String(item.rank)), el('span', 'pk-name', item.nickname),
                    el('strong', '', item.elo + ' 分'))
            } else {
                const who = el('div', 'pk-name', item.opponent)
                who.append(note(new Date(item.ts).toLocaleDateString('zh-CN')))
                row.append(who, el('span', '', item.myScore + ' : ' + item.oppScore),
                    el('strong', item.result === 'W' ? 'pk-win' : '', results[item.result]))
            }
            list.append(row)
        }
        if (!list.childElementCount) list.append(note('暂无记录'))
        ui.modal(entries ? '排位榜' : '对战记录', list, [{ label: '关闭', primary: true }])
    }

    return { home, matchCard, records, navigation }
}

import {
    accountStatus, avatarPath, getEndpoint, getProfile, login, logout, migrateGuest, randomName, recoverGuest,
    refreshProfile, register, requestDeletion, resetPassword, sendVerification, updateProfile,
    listDevices, revokeDevice,
} from './account/session.js';

export {
    avatarPath, getEndpoint, getGuestId, getProfile, getUserId, initAccount, saveSocketIdentity, socketIdentity,
} from './account/session.js';

const avatars = ['小猫', '狐狸', '小熊', '白兔', '熊猫', '猫头鹰', '企鹅', '青蛙', '小猪', '小狗', '考拉', '小鹿'];

function picture(ui, avatar, label = '') {
    const image = ui.el('img', 'account-picture');
    image.src = avatarPath(avatar);
    image.alt = label;
    return image;
}

function accountChanged(ui) {
    window.dispatchEvent(new Event('accountchange'));
    ui.go(4);
    ui.refreshWallet();
}

// Keep fields mounted across validation failures and rejected server requests.
function panel(ui, title, back) {
    const body = ui.el('div', 'account-panel');
    const controls = ui.el('div', 'account-controls');
    const message = ui.el('div', 'account-message');
    message.setAttribute('role', 'status');
    body.append(controls, message);
    const close = ui.modal(title, body, [{ label: back ? '返回' : '关闭', action: back }]);

    const note = text => controls.append(ui.el('p', 'account-note', text));
    const button = (text, action, css = 'btn') => {
        const node = ui.button(text, action, css);
        controls.append(node);
        return node;
    };
    function field(label, type, autocomplete) {
        const wrapper = ui.el('label', 'account-field', label);
        const input = ui.el('input');
        input.type = type;
        input.autocomplete = autocomplete;
        input.autocapitalize = 'none';
        input.spellcheck = false;
        wrapper.append(input);
        controls.append(wrapper);
        return input;
    }
    function run(task, done) {
        return async () => {
            if (controls.inert) return;
            const navigation = body.closest('dialog')?.querySelector('.modal-actions');
            if (navigation) navigation.inert = true;
            controls.inert = true;
            message.classList.remove('is-error');
            message.textContent = '正在处理…';
            try {
                const result = await task();
                message.textContent = '';
                if (body.isConnected) done(result);
            } catch (error) {
                message.classList.add('is-error');
                message.textContent = error.message;
                message.scrollIntoView({ block: 'nearest' });
            } finally {
                if (navigation) navigation.inert = false;
                controls.inert = false;
            }
        };
    }
    function save(label, task, success = '操作成功', css = 'btn primary') {
        button(label, run(task, () => {
            close();
            accountChanged(ui);
            ui.toast(success);
        }), css);
    }
    return { controls, note, button, field, run, save };
}

export function openAccount(ui) {
    const { user, secure, storageError, blocked, mismatch, source, canMigrate, canRecover } = accountStatus();
    const screen = panel(ui, '账户与安全');
    const { controls, button, note, save } = screen;
    if (storageError) {
        note('暂时无法读取账号，请解锁设备后重新打开应用。');
        return;
    }
    const profile = getProfile();
    const row = ui.el('div', 'account-user');
    const text = ui.el('div');
    const registered = user?.accountType === 'REGISTERED';
    text.append(ui.el('strong', '', user?.nickname || profile.name));
    if (user) {
        text.append(ui.el('p', 'account-note', (registered ? user.email : '游客账号') + ' · ID ' + user.userId));
        text.append(ui.el('p', 'account-note', '在线金币 ' + user.balance + '　排位分 ' + user.elo));
    } else {
        text.append(ui.el('p', 'account-note', '本机资料'));
    }
    row.append(picture(ui, user?.avatarValue || profile.avatar), text);
    controls.append(row);
    if (mismatch) {
        note('游客或账号来自 ' + source + '。');
        if (canMigrate) {
            note('确认后将向 ' + getEndpoint() + ' 提交旧游客凭证，保留原用户 ID 和在线资产。');
            save('信任此服务并迁移游客', migrateGuest, '游客迁移成功');
        } else {
            note('请切换到原账号服务。');
        }
        return;
    }
    if (!secure) {
        note('当前服务仅支持游客对战。绑定邮箱、登录和在线资料编辑需要启用 HTTPS 账号服务。');
        button('编辑本机资料', () => openProfile(ui, true), 'btn primary');
        return;
    }
    if (blocked) {
        note('会话已失效。请重新登录或恢复游客。');
    } else {
        if (!registered) {
            note('更换设备可能丢失游客进度。绑定邮箱后可找回在线金币和战绩。');
            button('绑定邮箱', () => authForm(ui, 'register'), 'btn primary');
        }
        button('编辑资料', () => openProfile(ui, true));
        save(user ? '刷新账号资料' : '创建在线游客', refreshProfile, '账号资料已更新', 'btn');
        if (user) {
            button('设备与会话', screen.run(listDevices, devices => devicesPanel(ui, devices)));
        }
    }
    if (canRecover && (!user || blocked)) {
        save('恢复保留的游客', recoverGuest, '游客已恢复');
    }
    button('登录已有账号', () => authForm(ui, 'login'));
    button('重置密码', () => authForm(ui, 'reset'));
    if (!user || blocked) button('撤销待注销', () => authForm(ui, 'cancel'));
    if (user && !blocked) {
        button('退出当前设备', () => logoutPanel(ui, false));
        button('退出全部设备', () => logoutPanel(ui, true));
        if (registered) button('申请注销账号', () => deletePanel(ui), 'btn account-danger');
    } else if (blocked) {
        button('移除失效身份', () => logoutPanel(ui, false), 'btn account-danger');
    }
}

export function openProfile(ui, fromAccount = false) {
    const { user, secure, blocked, mismatch, storageError } = accountStatus();
    if (blocked || mismatch || storageError) return openAccount(ui);
    const { controls, field, note, save } = panel(ui, secure ? '编辑资料' : '编辑本机资料',
        fromAccount ? () => openAccount(ui) : null);
    const profile = getProfile();
    let selected = profile.avatar;
    const grid = ui.el('div', 'account-avatars');
    avatars.forEach((label, index) => {
        const value = 'avatar_' + (index + 1);
        const choice = ui.button('', () => {
            selected = value;
            for (const item of grid.children) item.setAttribute('aria-pressed', String(item === choice));
        }, 'account-avatar');
        choice.setAttribute('aria-pressed', String(value === selected));
        choice.append(picture(ui, value, label));
        grid.append(choice);
    });
    controls.append(grid);
    const name = field('昵称', 'text', 'nickname');
    name.value = profile.name;
    const until = user?.nextNicknameChangeAt || 0;
    if (secure && until > Date.now()) {
        name.readOnly = true;
        note(new Date(until).toLocaleString('zh-CN') + ' 后可再次改名，期间可更换头像。');
    } else {
        const tools = ui.el('div', 'account-name-tools');
        const count = ui.el('span');
        function countName() {
            count.textContent = [...name.value.normalize('NFC')].length + '/16';
        }
        name.oninput = countName;
        countName();
        tools.append(ui.button('随机昵称', () => {
            name.value = randomName();
            countName();
        }, 'account-shuffle'), count);
        controls.append(tools);
        if (secure) note('自定义昵称需通过审核，每 7 天可改一次。保存时将连接在线账号服务。');
        else note('仅用于本机。对战时使用服务器分配的游客昵称和头像。');
    }
    save('保存', () => updateProfile(name.value, selected), '资料已保存');
}

function authForm(ui, mode) {
    const title = { login: '登录已有账号', register: '绑定邮箱', reset: '重置密码', cancel: '撤销待注销' }[mode];
    const { note, field, button, run, save } = panel(ui, title, () => openAccount(ui));
    const verify = mode === 'register' || mode === 'reset';
    if (mode === 'login') note('登录后将切换在线账号，游客金币和排位分不会合并。本机游戏进度独立保存。');
    if (mode === 'register') note('验证后将当前游客升级为邮箱账号，保留在线金币和战绩。');
    const email = field('邮箱', 'email', 'username');
    function address() {
        const value = email.value.trim();
        if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(value)) throw new Error('请输入有效邮箱地址。');
        return value;
    }
    let code;
    if (verify) {
        button('发送验证邮件', run(() => sendVerification(address(), mode === 'reset'), () => {
            ui.toast('请查看邮箱中的验证码');
            code.focus();
        }));
        code = field('邮箱验证码', 'text', 'one-time-code');
        code.inputMode = 'numeric';
        code.maxLength = 6;
    }
    const password = field(verify ? '设置新密码' : '密码', 'password', verify ? 'new-password' : 'current-password');
    if (verify) password.placeholder = '至少 8 位，最多 72 字节';
    save(title, () => {
        const mailbox = address();
        const secret = password.value;
        if (!secret) throw new Error('请输入密码。');
        if (!verify) return login(mailbox, secret, mode === 'cancel');
        if (!/^\d{6}$/.test(code.value)) throw new Error('请输入 6 位验证码。');
        if (secret.length < 8 || new TextEncoder().encode(secret).length > 72) {
            throw new Error('密码至少 8 位，最多 72 个字节。');
        }
        return mode === 'reset' ? resetPassword(mailbox, code.value, secret) : register(mailbox, secret, code.value);
    }, mode === 'reset' ? '密码已重置，请重新登录' : title + '成功');
}

function devicesPanel(ui, devices) {
    const { controls, note, button, run } = panel(ui, '设备与会话', () => openAccount(ui));
    if (!devices.length) note('没有活动设备。');
    for (const device of devices) {
        const row = ui.el('div', 'account-device');
        row.append(ui.el('strong', '', device.deviceName + (device.current ? ' · 当前设备' : '')));
        row.append(ui.el('p', 'account-note', new Date(device.lastActiveAt).toLocaleString('zh-CN')));
        controls.append(row);
        if (!device.current) {
            button('撤销设备会话', run(() => revokeDevice(device.deviceId), () => {
                devicesPanel(ui, devices.filter(item => item.deviceId !== device.deviceId));
            }));
        }
    }
}

function logoutPanel(ui, all) {
    const { blocked } = accountStatus();
    const title = blocked ? '移除失效身份' : all ? '退出全部设备' : '退出当前设备';
    const { note, save } = panel(ui, title, () => openAccount(ui));
    note('下次进入在线模式将创建新游客。未绑定邮箱的游客可能无法恢复，本机游戏进度独立保存。');
    save('确认' + title, () => logout(all), blocked ? '已移除失效身份' : '已退出');
}

function deletePanel(ui) {
    const { note, field, save } = panel(ui, '申请注销账号', () => openAccount(ui));
    note('申请后全部设备将退出登录。7 天内可用邮箱和密码撤销，期满后账号将永久删除。');
    const password = field('验证当前密码', 'password', 'current-password');
    save('确认申请注销', () => {
        if (!password.value) throw new Error('请输入密码。');
        return requestDeletion(password.value);
    }, '已提交注销申请', 'btn account-danger');
}

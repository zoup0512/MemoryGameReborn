// Only the app's Keychain bridge receives identity and session data.
let endpoint = '';
let saved = { local: { name: '清风小鹿', avatar: 'avatar_1' } };
let storageError = false;
let pending = Promise.resolve();

const handlers = () => window.webkit?.messageHandlers;
const unavailable = '无法读取安全存储，请解锁设备后重新打开应用。';
const differentServer = '账号属于另一台服务器，请返回原服务或在账号中心迁移游客。';
const expired = '会话已失效，请在账号中心重新登录或恢复游客。';
const invalidResponse = '无法核验服务器返回的账号资料，请刷新后重试。';
const avatarPattern = /^avatar_([1-9]|1[0-2])$/;

export function avatarPath(value) {
    return 'account/' + (avatarPattern.test(value) ? value : 'avatar_1') + '.svg';
}

export function randomName() {
    const pick = words => words[Math.floor(Math.random() * words.length)];
    return pick(['清风','暖阳','星光','月色','晨露','云间','山林','秋叶','春雨','蓝天','溪边','晴空'])
        + pick(['小鹿','白兔','松鼠','海豚','熊猫','小狐','雪鸮','小猫','企鹅','水獭','小熊','考拉']);
}

function randomId(length) {
    const bytes = crypto.getRandomValues(new Uint8Array(length));
    return Array.from(bytes, byte => byte.toString(16).padStart(2, '0')).join('');
}

// Serialize rotation and writes. Refresh tokens are single-use on the server.
function enqueue(task) {
    const result = pending.then(() => {
        if (storageError) throw new Error(unavailable);
        return task();
    });
    pending = result.catch(() => {});
    return result;
}

async function persist(next) {
    if (!next.guestId) next.guestId = randomId(16);
    try {
        if (handlers()?.native) {
            await handlers().native.postMessage({ action: 'secret', value: JSON.stringify(next) });
        } else {
            // Browser preview can edit a local profile but has no account transport.
            localStorage.setItem('memory.localProfile', JSON.stringify({ local: next.local, guestId: next.guestId }));
        }
    } catch {
        throw new Error('账号保存失败，请解锁设备后重试。');
    }
    saved = next;
}

export async function initAccount() {
    try {
        if (handlers()?.native) {
            const raw = await handlers().native.postMessage({ action: 'secret' });
            if (raw != null) {
                const value = JSON.parse(raw);
                if (!value?.local?.name || !avatarPattern.test(value.local.avatar)
                    || (value.endpoint && !value.installationId)
                    || (value.auth && (!value.auth.user?.userId || !value.auth.refreshToken))
                    || (value.legacy && (!value.legacy.user?.userId || !value.legacy.token))) {
                    throw new Error(unavailable);
                }
                saved = value;
            } else {
                await persist({ local: { name: randomName(), avatar: 'avatar_1' } });
            }
        } else {
            const preview = JSON.parse(localStorage.getItem('memory.localProfile'));
            if (preview?.local && preview.guestId) saved = { local: preview.local, guestId: preview.guestId };
            else await persist({ local: { name: randomName(), avatar: 'avatar_1' } });
        }
    } catch {
        storageError = true;
    }
    // Reading the native configuration makes no network request.
    endpoint = '';
    if (handlers()?.network && handlers()?.native) {
        try {
            endpoint = await handlers().network.postMessage({ action: 'endpoint' }) || '';
        } catch {
            endpoint = '';
        }
    }
}

export function getEndpoint() {
    return endpoint;
}

export function accountStatus() {
    const secure = endpoint.startsWith('wss://');
    const mismatch = saved.endpoint && saved.endpoint !== endpoint;
    return {
        secure, storageError, mismatch, source: saved.endpoint,
        user: saved.auth?.user || saved.legacy?.user,
        blocked: saved.blocked,
        canMigrate: secure && mismatch && !!saved.legacy,
        canRecover: !!saved.stash || (saved.blocked && saved.auth?.user.accountType === 'GUEST'),
    };
}

export function getProfile() {
    const { user, secure, mismatch } = accountStatus();
    return secure && user && !mismatch
        ? { name: user.nickname, avatar: user.avatarValue }
        : { ...saved.local };
}

export function getUserId() {
    const { user, blocked, mismatch } = accountStatus();
    return blocked || mismatch ? null : user?.userId ?? null;
}

export function getGuestId() {
    return saved.auth?.user.accountType === 'REGISTERED' ? null : saved.guestId ?? null;
}

const errors = {
    INVALID_CREDENTIALS: '邮箱或密码错误，请检查登录信息。',
    INVALID_VERIFICATION_CODE: '验证码错误或已过期，请重新获取。',
    EMAIL_TAKEN: '这个邮箱已绑定其他账号。',
    INVALID_EMAIL: '请输入有效邮箱地址。',
    INVALID_PASSWORD: '密码至少 8 位，最多 72 个字节。',
    MAIL_UNAVAILABLE: '邮件服务暂不可用，请稍后再试。',
    ACCOUNT_PENDING_DELETION: '此账号在注销冷静期，可选择撤销注销。',
    ACCOUNT_IN_MATCH: '请先结束排队、练习或对局。',
    ACCOUNT_DELETED: '账号已删除或已过撤销期限。',
    ACCOUNT_BANNED: '账号暂时无法使用。',
    SESSION_REVOKED: expired,
    TOKEN_EXPIRED: expired,
    INVALID_NICKNAME: '昵称需 2 至 16 个字符，不能含隐藏字符。',
    NICKNAME_REJECTED: '昵称未通过审核，请换一个。',
    NICKNAME_PENDING: '昵称审核尚未完成，请稍后再试。',
    NICKNAME_MODERATION_UNAVAILABLE: '昵称审核暂不可用，可单独更换头像。',
    NICKNAME_COOLDOWN: '七天内只能修改一次昵称，可单独更换头像。',
    PROFILE_CHANGED: '资料已在其他设备更新，请先刷新。',
};

async function request(path, body, token, method = 'POST') {
    if (!endpoint.startsWith('wss://')) throw new Error('邮箱账号需要 HTTPS 服务。');
    const headers = { Accept: 'application/json' };
    if (token) headers.Authorization = 'Bearer ' + token;
    const value = { method, url: 'https://' + new URL(endpoint).host + '/api/v2' + path, headers };
    if (body) {
        headers['Content-Type'] = 'application/json';
        value.body = JSON.stringify(body);
    }
    let response;
    try {
        response = await handlers().network.postMessage({ action: 'request', value });
    } catch {
        throw new Error('账号服务连接失败，请检查网络后重试。');
    }
    const { status } = response;
    let result;
    try {
        result = JSON.parse(response.body);
    } catch {
        throw new Error('账号服务返回异常，请稍后重试。');
    }
    if (status < 200 || status >= 300) {
        const fallback = status === 429 ? '操作过于频繁，请稍后重试。' : '账号操作失败，请稍后重试。';
        const message = Object.hasOwn(errors, result.code) ? errors[result.code] : fallback;
        throw Object.assign(new Error(message), { status, code: result.code });
    }
    return result;
}

function validateUser(user, expectedId) {
    if (!(user?.userId > 0) || (expectedId && user.userId !== expectedId)
        || !user.nickname || !avatarPattern.test(user.avatarValue)) {
        throw new Error(invalidResponse);
    }
}

async function prepare() {
    if (!endpoint) throw new Error('在线模式需要在 iOS 应用中打开。');
    if (saved.endpoint && saved.endpoint !== endpoint) throw new Error(differentServer);
    if (!saved.endpoint) {
        // A lost guest-creation response must be recoverable with this exact installation.
        await persist({ ...saved, endpoint, installationId: randomId(16), guestSecret: randomId(32) });
    }
}

function device(identity = saved) {
    return { installationId: identity.installationId, deviceName: 'iPhone' };
}

async function accept(auth, expectedId, identity = saved) {
    validateUser(auth?.user, expectedId);
    if (!auth.accessToken || !auth.refreshToken || !auth.accessExpiresAt) throw new Error(invalidResponse);
    const next = { ...identity, endpoint, auth, blocked: false };
    delete next.legacy;
    if (auth.user.accountType === 'REGISTERED') delete next.guestSecret;
    await persist(next);
    return auth.accessToken;
}

async function accessToken(refresh = false) {
    await prepare();
    if (saved.blocked) throw new Error(expired);
    const { auth } = saved;
    if (!auth) {
        const data = { ...device(), guestSecret: saved.guestSecret };
        return accept(await request('/auth/guest', data));
    }
    if (!refresh && auth.accessExpiresAt > Date.now() + 30000) return auth.accessToken;
    try {
        const next = await request('/auth/refresh', { refreshToken: auth.refreshToken });
        return await accept(next, auth.user.userId);
    } catch (error) {
        if (error.status === 401 || error.status === 403) {
            await persist({ ...saved, blocked: true });
            throw new Error(expired);
        }
        throw error;
    }
}

async function authorized(path, data, method) {
    const token = await accessToken();
    try {
        return await request(path, data, token, method);
    } catch (error) {
        // Delete also validates a password. Wrong password is not a rejected bearer.
        if (error.status !== 401 || (path === '/me/delete-request' && error.code === 'INVALID_CREDENTIALS')) throw error;
        return request(path, data, await accessToken(true), method);
    }
}

export function socketIdentity(refresh = false) {
    return enqueue(async () => {
        await prepare();
        let token;
        if (endpoint.startsWith('wss://')) {
            token = await accessToken(refresh);
        } else {
            if (refresh) throw new Error('游客凭证已失效，请检查账号服务。');
            token = saved.legacy?.token;
        }
        return { uuid: saved.installationId, token, userId: getUserId() };
    });
}

export function saveSocketIdentity(data) {
    return enqueue(async () => {
        if (saved.endpoint !== endpoint || saved.blocked || !data.token) throw new Error(invalidResponse);
        const user = {
            userId: data.userId, nickname: data.nickname,
            avatarValue: data.avatarValue || 'avatar_1', accountType: data.accountType || 'GUEST',
            elo: data.elo, balance: data.balance,
        };
        validateUser(user, getUserId());
        if (endpoint.startsWith('wss://')) {
            const { auth } = saved;
            if (!auth || auth.accessToken !== data.token) throw new Error(invalidResponse);
            await persist({ ...saved, auth: { ...auth, user: { ...auth.user, ...user } } });
        } else {
            await persist({ ...saved, legacy: { user, token: data.token } });
        }
    });
}

export function migrateGuest() {
    return enqueue(async () => {
        if (!accountStatus().canMigrate) throw new Error(differentServer);
        const guest = { ...device(), guestSecret: saved.guestSecret };
        let auth;
        try {
            auth = await request('/auth/migrate', { ...guest, legacyToken: saved.legacy.token });
        } catch (error) {
            // The original migration may already have committed despite a lost reply.
            if (error.status !== 401) throw error;
            auth = await request('/auth/guest', guest);
        }
        await accept(auth, saved.legacy.user.userId);
    });
}

export function updateProfile(name, avatar) {
    return enqueue(async () => {
        const profile = getProfile();
        const nickname = name.replace(/^ +| +$/g, '').normalize('NFC');
        const changes = {};
        if (nickname !== profile.name) {
            const count = [...nickname].length;
            const forbidden = /[\p{C}\u034f\u2800\u115f\u1160\u3164\uffa0\ufe00-\ufe0f\u{e0100}-\u{e01ef}]|[^\S ]/u;
            if (count < 2 || count > 16 || forbidden.test(nickname)) throw new Error(errors.INVALID_NICKNAME);
            changes.nickname = nickname;
        }
        if (!avatarPattern.test(avatar)) throw new Error('请选择内置头像。');
        if (!accountStatus().secure) {
            await persist({ ...saved, local: { name: nickname, avatar } });
            return;
        }
        if (avatar !== profile.avatar) changes.avatarValue = avatar;
        if (Object.keys(changes).length === 0) return;
        const user = await authorized('/me/profile', changes, 'PATCH');
        validateUser(user, saved.auth.user.userId);
        if ((changes.nickname && user.nickname !== nickname) || (changes.avatarValue && user.avatarValue !== avatar)) {
            throw new Error(invalidResponse);
        }
        await persist({ ...saved, auth: { ...saved.auth, user } });
    });
}

export function refreshProfile() {
    return enqueue(async () => {
        const user = await authorized('/me', null, 'GET');
        validateUser(user, saved.auth.user.userId);
        await persist({ ...saved, auth: { ...saved.auth, user } });
    });
}

export function sendVerification(email, reset) {
    return enqueue(() => reset
        ? request('/auth/password-reset/request', { email })
        : authorized('/account/email-verification', { email }));
}

export function resetPassword(email, verificationCode, newPassword) {
    return enqueue(async () => {
        await request('/auth/password-reset/confirm', { email, verificationCode, newPassword });
        if (saved.auth?.user.email?.toLowerCase() === email.toLowerCase()) {
            await persist({ ...saved, blocked: true });
        }
    });
}

export function register(email, password, verificationCode) {
    return enqueue(async () => {
        const auth = await authorized('/auth/register', { email, password, verificationCode });
        await accept(auth, saved.auth.user.userId);
    });
}

export function login(email, password, cancelDeletion) {
    return enqueue(async () => {
        await prepare();
        if (saved.auth && !saved.blocked) {
            try {
                await accessToken();
            } catch (error) {
                if (!saved.blocked) throw error;
            }
        }
        const next = { ...saved };
        if (saved.auth?.user.accountType === 'GUEST') {
            next.stash = {
                userId: saved.auth.user.userId,
                guestId: saved.guestId,
                installationId: saved.installationId,
                guestSecret: saved.guestSecret,
            };
        }
        const path = cancelDeletion ? '/auth/delete-cancel' : '/auth/login';
        const auth = await request(path, { email, password, ...device() });
        if (saved.auth && !saved.blocked && saved.auth.user.userId !== auth.user.userId) {
            try {
                await request('/auth/logout', {}, saved.auth.accessToken);
            } catch (error) {
                if (error.status !== 401) {
                    await request('/auth/logout', {}, auth.accessToken).catch(() => {});
                    throw new Error('原账号退出未确认，请重试。');
                }
            }
        }
        await accept(auth, null, next);
    });
}

export function recoverGuest() {
    return enqueue(async () => {
        const { canRecover, mismatch } = accountStatus();
        if (mismatch || !canRecover || (saved.auth && !saved.blocked)) throw new Error('请先退出当前账号。');
        const guest = saved.stash || saved;
        const data = { ...device(guest), guestSecret: guest.guestSecret };
        const auth = await request('/auth/guest', data);
        await accept(auth, guest.userId || saved.auth.user.userId, {
            local: saved.local, guestId: guest.guestId,
            installationId: guest.installationId, guestSecret: guest.guestSecret,
        });
    });
}

export function logout(allDevices) {
    return enqueue(async () => {
        if (!saved.blocked) await authorized(allDevices ? '/auth/logout-all' : '/auth/logout', {});
        await persist({ local: saved.local, stash: saved.stash });
    });
}

export function requestDeletion(password) {
    return enqueue(async () => {
        await authorized('/me/delete-request', { password });
        await persist({ ...saved, blocked: true });
    });
}

export function listDevices() {
    return enqueue(async () => (await authorized('/me/devices', null, 'GET')).devices);
}

export function revokeDevice(id) {
    return enqueue(() => authorized('/me/devices/' + encodeURIComponent(id), null, 'DELETE'));
}

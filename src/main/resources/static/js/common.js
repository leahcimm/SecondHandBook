// 各頁面共用的東西：科目清單、書況等級、交付方式、文字跳脫、導覽列和登入者、呼叫 API、購物車

// 科目清單（刊登頁的下拉選單、列表頁的篩選都用這份）
const SUBJECTS = [
    '計算機概論', '程式設計', '資料結構', '演算法', '離散數學',
    '微積分', '線性代數', '機率與統計', '計算機組織', '作業系統',
    '資料庫系統', '計算機網路', '軟體工程', '通識', '其他'
];

function fillSubjectOptions(select) {
    SUBJECTS.forEach(subject => {
        const option = document.createElement('option');
        option.value = subject;
        option.textContent = subject;
        select.appendChild(option);
    });
}

// 書況五級（和後端 Book.CONDITION_GRADES 同順序），說明會顯示在選單與卡片上
const CONDITION_GRADES = [
    { grade: '全新', description: '未使用，無任何痕跡' },
    { grade: '近全新', description: '翻閱過，無畫記、無折痕' },
    { grade: '良好', description: '少量畫記或筆記（10 頁以內），無缺頁' },
    { grade: '普通', description: '大量畫記或筆記，封面有磨損，無缺頁' },
    { grade: '有缺損', description: '有缺頁、破損或水漬，需在描述中說明' }
];

function fillConditionOptions(select, withDescription) {
    CONDITION_GRADES.forEach(item => {
        const option = document.createElement('option');
        option.value = item.grade;
        option.textContent = withDescription ? `${item.grade}：${item.description}` : item.grade;
        select.appendChild(option);
    });
}

function conditionDescription(grade) {
    const item = CONDITION_GRADES.find(c => c.grade === grade);
    return item ? item.description : '';
}

// 交付方式的文字：校內面交一律可以，可寄送時再加上運費
function deliveryText(book) {
    if (!book.shippable) return '校內面交';
    return book.shippingFee === 0 ? '校內面交／可寄送（免運費）' : `校內面交／可寄送（運費 ${book.shippingFee} 元）`;
}

// 「作者・版次」的文字，沒填的部分省略（T13）
function authorEditionText(book) {
    return [book.author, book.edition].filter(Boolean).join('・');
}

function bookDetailUrl(id) {
    return 'book-detail.html?id=' + encodeURIComponent(id);
}

// 使用者輸入的文字放進 HTML 前先跳脫，避免 <script> 被執行（NFR-04）
function escapeHtml(text) {
    if (text === null || text === undefined) return '';
    return String(text)
        .replace(/&/g, '&amp;')
        .replace(/</g, '&lt;')
        .replace(/>/g, '&gt;')
        .replace(/"/g, '&quot;')
        .replace(/'/g, '&#39;');
}

// ===== 共用導覽列和登入者 =====
// 每一頁放 <nav id="navbar"></nav>，再 await renderNavbar()，拿到登入者（沒登入是 null）。
// 登入者的資料是 {id, name, email, contact, admin}，從後端 GET /api/auth/me 取得（T05）。
// admin 是 true 時導覽列多一個「管理後台」（T06 審核書籍、T22 帳號管理、T29 統計）；只是決定要不要顯示，真正的權限由後端檢查。
let currentUser = null;

const NAV_LINKS = [
    ['index.html', '書籍列表', 'fa-th-large', '#books'],
    ['sell.html', '刊登書籍', 'fa-plus', ''],
    ['cart.html', '購物車', 'fa-shopping-cart', '', 'cartCount'],
    ['orders.html', '我的訂單', 'fa-receipt', '', 'unreadCount'],
    ['my-books.html', '我的刊登', 'fa-book-open', '']
];

const BRAND_MARK = `<svg viewBox="0 0 28 30" aria-hidden="true">
    <path class="sail-left" d="M13 1v20H3Q10 12 13 1Z" fill="currentColor"/><path class="sail-right" d="M15.5 5Q23 13 25 21h-9.5Z" fill="var(--accent)"/>
    <path class="hull" d="M1 24h26q-2 5-6 5H7q-4 0-6-5Z" fill="currentColor"/></svg>`;

// 導覽列的圖示：平常只有圖示，滑鼠指過去、用鍵盤選到時展開文字；目前這一頁有底色
function navIcon(href, label, icon, { id = '', badge = '', hash = '' } = {}) {
    const page = window.location.pathname.split('/').pop() || 'index.html';
    const current = page === href.split('?')[0] ? ' aria-current="page"' : '';
    return `<a class="nav-icon" href="${href}${hash}"${id ? ` id="${id}"` : ''}${current}>
        <i class="fas ${icon}" aria-hidden="true"></i><span class="nav-label"><span>${label}</span></span>${badge ? `<span class="badge count" id="${badge}"></span>` : ''}</a>`;
}

// T31 示範：窄螢幕導覽列的兩種做法，網址加 ?nav=menu 或 ?nav=bottom 切換（記在這個分頁）。Michael 選定後只留一種，刪掉這段
const NAV_DEMO = (() => {
    const asked = new URLSearchParams(window.location.search).get('nav');
    try {
        if (asked) sessionStorage.setItem('navDemo', asked);
        return sessionStorage.getItem('navDemo') === 'menu' ? 'menu' : 'bottom';
    } catch (e) {
        return asked === 'menu' ? 'menu' : 'bottom';
    }
})();

// 收合選單：窄螢幕時 .nav-links 變成按「選單」才出現的浮層；變寬時恢復成一般的導覽列
function setupNavMenu(nav) {
    const links = nav.querySelector('.nav-links');
    links.id = 'navMenu';
    links.insertAdjacentHTML('beforebegin', `<button class="nav-menu-button" type="button" popovertarget="navMenu" aria-controls="navMenu">
        <i class="fas fa-bars" aria-hidden="true"></i>選單</button>`);
    const narrow = matchMedia('(max-width: 991.98px)');
    const sync = () => narrow.matches ? links.setAttribute('popover', 'auto') : links.removeAttribute('popover');
    narrow.addEventListener('change', sync);
    sync();
}

// 小船 logo：指過去時船往右駛，「海大二手書」在船經過的地方從水線下升起；離開時倒回去（動作在 site.css）
function setupBrand(brand) {
    const toggle = open => brand.classList.toggle('is-open', open);
    let hovering = false;
    ['pointerenter', 'focus'].forEach(type => brand.addEventListener(type, () => { hovering = true; toggle(true); }));
    ['pointerleave', 'blur'].forEach(type => brand.addEventListener(type, () => { hovering = false; toggle(false); }));
    // 剛進網站時先展開一次，讓人知道這是什麼網站
    if (document.querySelector('.scene-canvas')) {
        setTimeout(() => toggle(true), 600);
        setTimeout(() => { if (!hovering) toggle(false); }, 4200);
    }
}

function renderFooter() {
    const footer = document.createElement('footer');
    footer.className = 'site-footer';
    footer.innerHTML = '<strong>海大二手書</strong>　海大同學買賣二手課本的平台';
    document.body.appendChild(footer);
}

// 按鈕的光點跟著滑鼠
document.addEventListener('pointermove', e => {
    const button = e.target.closest?.('.btn-primary, .btn-success');
    if (!button) return;
    const rect = button.getBoundingClientRect();
    button.style.setProperty('--x', `${e.clientX - rect.left}px`);
    button.style.setProperty('--y', `${e.clientY - rect.top}px`);
});

// 立體書的 HTML，照片網址要先跳脫
function book3dHtml(imageUrl, alt = '') {
    const src = escapeHtml(imageUrl);
    return `<span class="book3d"><img class="front" src="${src}" alt="${escapeHtml(alt)}"><span class="leaves"></span><img class="mirror" src="${src}" alt=""></span>`;
}

// 滑鼠在封面上移動時，書跟著轉
function setupTilt(container) {
    container.addEventListener('pointermove', e => {
        const cover = e.target.closest('.cover');
        if (!cover) return;
        const rect = cover.getBoundingClientRect(), book = cover.querySelector('.book3d');
        const x = (e.clientX - rect.left) / rect.width - .5, y = (e.clientY - rect.top) / rect.height - .5;
        book.style.setProperty('--ry', `${x * 44}deg`);
        book.style.setProperty('--rx', `${y * -24}deg`);
    });
    container.addEventListener('pointerout', e => {
        const cover = e.target.closest('.cover');
        if (!cover || cover.contains(e.relatedTarget)) return;
        ['--rx', '--ry'].forEach(name => cover.querySelector('.book3d').style.removeProperty(name));
    });
}

// 加入購物車按鈕：指著時火柴人不斷推車經過，離開後推完這一趟才停（動作在 site.css）
const CART_PUSHER = `<svg class="pusher" viewBox="0 0 58 34" aria-hidden="true">
    <g class="walker"><circle cx="17" cy="6.5" r="3.7"/><path d="M15.5 11 12 21M15 13.5 21 17 27 14"/><path class="leg" d="M12 21 13 26 12 31.5"/><path class="leg" d="M12 21 13 26 12 31.5"/></g>
    <path d="M26 13H30L34 26H49L52 16H31"/><path class="cargo" d="M36 14V7H40V14M42 14 44 5 48 6 46 14"/><circle cx="37" cy="30" r="2"/><circle cx="47" cy="30" r="2"/></svg>`;
['pointerover', 'focusin'].forEach(type => document.addEventListener(type, e => e.target.closest?.('.add-to-cart')?.classList.add('is-pushing')));
document.addEventListener('animationiteration', e => {
    if (e.animationName === 'push-cart' && !e.target.matches(':hover, :focus-visible')) e.target.classList.remove('is-pushing');
});

// 加入購物車時，封面飛進導覽列的購物車；購物車收在選單裡時，飛進「選單」按鈕
function flyToCart(image) {
    const link = document.getElementById('cartCount')?.closest('.nav-icon');
    const cart = link?.getClientRects().length ? link : document.querySelector('.nav-menu-button');
    if (!image || !cart || matchMedia('(prefers-reduced-motion: reduce)').matches) return;
    const from = image.getBoundingClientRect(), to = cart.getBoundingClientRect();
    const cover = document.createElement('img');
    cover.src = image.src;
    cover.className = 'flying-cover';
    cover.style.width = `${from.width}px`;
    cover.style.height = `${from.height}px`;
    document.body.appendChild(cover);
    const endX = to.left + to.width / 2 - from.width / 2, endY = to.top + to.height / 2 - from.height / 2;
    cover.animate([
        { transform: `translate(${from.left}px, ${from.top}px)`, easing: 'cubic-bezier(.3, 0, .6, 1)' },
        { transform: `translate(${(from.left + endX) / 2}px, ${Math.min(from.top, endY) + 60}px) rotate(200deg) scale(.55)`, offset: .55, easing: 'cubic-bezier(.4, 0, .9, .6)' },
        { transform: `translate(${endX}px, ${endY}px) rotate(360deg) scale(.06)`, opacity: .6 }
    ], { duration: 850 }).onfinish = () => {
        cover.remove();
        cart.animate([{ transform: 'scale(1)' }, { transform: 'scale(1.3) rotate(-8deg)' }, { transform: 'scale(1)' }], { duration: 380, easing: 'ease-out' });
    };
}

async function renderNavbar() {
    const nav = document.getElementById('navbar');
    nav.className = 'site-nav';
    nav.setAttribute('aria-label', '主選單');
    nav.innerHTML = `
        <div class="container">
            <a class="brand" href="index.html" aria-label="海大二手書交易平台首頁">${BRAND_MARK}
                <span class="brand-chars" aria-hidden="true">${[...'海大二手書'].map(char => `<span><b>${char}</b></span>`).join('')}</span></a>
            <div class="nav-links">
                ${NAV_LINKS.map(([href, label, icon, hash, badge]) => navIcon(href, label, icon, { hash, badge })).join('')}
                <span class="user-area" id="userArea"></span>
            </div>
        </div>`;
    document.documentElement.dataset.nav = NAV_DEMO;
    if (NAV_DEMO === 'menu') setupNavMenu(nav);
    setupBrand(nav.querySelector('.brand'));
    renderFooter();
    updateCartCount();
    currentUser = await fetchCurrentUser();
    const userArea = document.getElementById('userArea');
    if (currentUser) {
        userArea.innerHTML = `
            ${currentUser.admin ? navIcon('admin.html', '管理後台', 'fa-user-shield', { id: 'adminLink' }) : ''}
            <span class="nav-icon" id="loginUserName" tabindex="0"><i class="fas fa-user" aria-hidden="true"></i><span class="nav-label"><span>${escapeHtml(currentUser.name)}</span></span></span>
            <button class="nav-icon" id="logoutButton"><i class="fas fa-sign-out-alt" aria-hidden="true"></i><span class="nav-label"><span>登出</span></span></button>`;
        document.getElementById('logoutButton').addEventListener('click', logout);
        refreshUnread();
    } else {
        userArea.innerHTML = navIcon('register.html', '註冊', 'fa-user-plus', { id: 'registerLink' })
            + navIcon(loginUrl(), '登入', 'fa-user', { id: 'loginLink' });
    }
    return currentUser;
}

// ===== 未讀訊息（US06） =====
// unread 是 {total, orders: {訂單編號: 未讀數}}。導覽列顯示總數；
// 數字更新時發出 unreadchange 事件，我的訂單頁用它更新每筆訂單的未讀數。
let unread = { total: 0, orders: {} };

function setUnread(next) {
    unread = next;
    const badge = document.getElementById('unreadCount');
    badge.textContent = unread.total > 0 ? unread.total : '';
    badge.title = unread.total > 0 ? `${unread.total} 則未讀訊息` : '';
    document.dispatchEvent(new Event('unreadchange'));
}

// 用 fetch 不用 api()：未讀數只是提示，拿不到時不跳轉、也不顯示錯誤
async function refreshUnread() {
    try {
        const response = await fetch('/api/messages/unread');
        if (response.ok) setUnread(await response.json());
    } catch (e) {
        // 下次再更新
    }
}

// 切回這個分頁時更新一次
document.addEventListener('visibilitychange', () => {
    if (!document.hidden && currentUser) refreshUnread();
});

// 問後端目前是誰登入；沒登入（401）或連不上都當成沒登入
async function fetchCurrentUser() {
    try {
        const response = await fetch('/api/auth/me');
        return response.ok ? await response.json() : null;
    } catch (e) {
        return null;
    }
}

async function logout() {
    try {
        await fetch('/api/auth/logout', { method: 'POST' });
    } catch (e) {
        // 連不上也照樣回首頁
    }
    window.location.href = 'index.html';
}

// 登入頁的網址，帶上目前這一頁，登入後回到這裡
function loginUrl() {
    const here = window.location.pathname + window.location.search;
    return 'login.html?next=' + encodeURIComponent(here);
}

function goLogin() {
    window.location.href = loginUrl();
}

// localStorage 在無痕視窗或被封鎖時可能丟錯，所以都包 try/catch
function storageGet(key, fallback) {
    try {
        const raw = localStorage.getItem(key);
        return raw === null ? fallback : JSON.parse(raw);
    } catch (e) {
        return fallback;
    }
}

function storageSet(key, value) {
    try {
        localStorage.setItem(key, JSON.stringify(value));
    } catch (e) {
        console.warn('無法存到瀏覽器：', e);
    }
}

// ===== 呼叫要登入的 API =====
// 登入靠 Session Cookie，瀏覽器會自動帶上（同源），不用另外加標頭。
// 後端錯誤統一是 {"message": "..."}，這裡轉成 Error 丟出，畫面再顯示 error.message。
// 收到 401（沒登入或登入過期）時，直接帶使用者到登入頁，登入後回到原本那一頁。
async function api(path, options = {}) {
    const headers = Object.assign({}, options.headers || {});
    // body 是字串時才是 JSON；FormData（上傳照片）要讓瀏覽器自己設 Content-Type
    if (typeof options.body === 'string') headers['Content-Type'] = 'application/json';
    let response;
    try {
        response = await fetch(path, Object.assign({}, options, { headers }));
    } catch (e) {
        throw new Error('無法連線到伺服器，請稍後再試');
    }
    if (response.status === 401) {
        goLogin();
        throw new Error('請先登入');
    }
    const data = await response.json().catch(() => ({}));
    if (!response.ok) {
        throw new Error(data.message || `操作失敗（HTTP ${response.status}）`);
    }
    return data;
}

// ===== 購物車（存在瀏覽器，PLAN 技術決定） =====
// 每一項是加入當下書的資料：{ id, title, author, edition, price, sellerId, sellerName, shippable, shippingFee }
// 賣家用 sellerId 分辨（T12），姓名可能重複。T04 存的舊項目沒有 sellerId，讀出來時直接略過。
function getCart() {
    const cart = storageGet('cart', []);
    return Array.isArray(cart) ? cart.filter(item => item && item.sellerId) : [];
}

function saveCart(cart) {
    storageSet('cart', cart);
    updateCartCount();
}

function updateCartCount() {
    const badge = document.getElementById('cartCount');
    if (badge) {
        const count = getCart().length;
        badge.textContent = count > 0 ? count : '';
    }
}

// 書籍狀態：只有管理員核准過的「上架中」可以加入購物車（T06，和後端 OrderService 一致）
const ORDERABLE_BOOK_STATUSES = ['上架中'];

// 購買按鈕（列表和詳細頁共用）：自己的書不顯示購買按鈕（US05 測試方法）。
// 列表只會有「上架中」的書；其他狀態是詳細頁會遇到
function cartButton(book) {
    if (book.status === '保留中') return '<span class="text-muted"><i class="fas fa-lock"></i> 已保留，暫時不能購買</span>';
    if (book.status === '已售出') return '<span class="text-muted"><i class="fas fa-check"></i> 已售出</span>';
    if (currentUser && book.sellerId === currentUser.id) return '<span class="text-muted small">這是你刊登的書</span>';
    if (!ORDERABLE_BOOK_STATUSES.includes(book.status)) return '';
    if (!book.sellerId) return '<span class="text-muted small">沒有賣家資料，不能下單</span>';
    if (getCart().some(item => item.id === book.id)) {
        return '<a class="btn btn-outline-secondary btn-sm" href="cart.html"><i class="fas fa-check"></i> 已在購物車</a>';
    }
    return `<button class="btn btn-primary btn-sm add-to-cart" data-id="${escapeHtml(book.id)}">
                <span class="cart-text">加入購物車</span><span class="cart-text pushed" aria-hidden="true">加入購物車</span>${CART_PUSHER}</button>`;
}

function toCartItem(book) {
    return {
        id: book.id, title: book.title, author: book.author, edition: book.edition, price: book.price,
        sellerId: book.sellerId, sellerName: book.sellerName, shippable: book.shippable, shippingFee: book.shippingFee
    };
}

// 加入購物車，回傳有沒有加入。購物車已有同名書籍（不同賣家）時先提示（US04 註記）
function addToCart(book) {
    const cart = getCart();
    const sameTitle = cart.find(item => item.title === book.title);
    if (sameTitle && !confirm(`購物車已有同名書籍《${book.title}》（賣家：${sameTitle.sellerName}），仍要加入嗎？`)) {
        return false;
    }
    cart.push(toCartItem(book));
    saveCart(cart);
    showAlert('message', 'success', `已加入購物車：《${book.title}》`);
    return true;
}

// 書籍狀態的標籤顏色（我的刊登、審核頁用）
const BOOK_STATUS_BADGE = {
    '待審核': 'bg-warning text-dark',
    '上架中': 'bg-success',
    '已退回': 'bg-danger',
    '保留中': 'bg-info text-dark',
    '已售出': 'bg-secondary',
    '已下架': 'bg-dark'
};

function formatTime(time) {
    return time ? time.replace('T', ' ').substring(0, 16) : '';
}

function showAlert(containerId, type, message) {
    document.getElementById(containerId).innerHTML =
        `<div class="alert alert-${type} alert-dismissible fade show">${escapeHtml(message)}` +
        '<button type="button" class="btn-close" data-bs-dismiss="alert"></button></div>';
}

/* ==========================================================================
   TaskFlow — browser client
   Vanilla JavaScript. Talks to the Spring Boot REST API. No framework,
   no bundler, no build step.

   Sections
   01. Constants & state
   02. Helpers (DOM, formatting, motion, toast)
   03. Inline icons
   04. API client
   05. Theme
   06. Authentication
   07. Projects
   08. Stats
   09. Tasks & board
   10. Drag and drop
   11. Modals
   12. Events
   13. Boot
   ========================================================================== */

'use strict';

/* ------------------------------------------------------ 01. constants/state */

const API_BASE = '/api';
const TOKEN_KEY = 'taskflow.token';
const THEME_KEY = 'taskflow.theme';

const STATUSES = [
    { key: 'TODO', label: 'To do' },
    { key: 'IN_PROGRESS', label: 'In progress' },
    { key: 'IN_REVIEW', label: 'In review' },
    { key: 'DONE', label: 'Done' }
];

const state = {
    token: localStorage.getItem(TOKEN_KEY),
    user: null,
    projects: [],
    project: null,
    tasks: [],
    lastStats: null,
    filters: { search: '', priority: '', status: '' }
};

/* ------------------------------------------------------------- 02. helpers */

const $ = (selector, root = document) => root.querySelector(selector);
const $$ = (selector, root = document) => Array.from(root.querySelectorAll(selector));

function escapeHtml(value) {
    return String(value ?? '').replace(/[&<>"']/g, character => ({
        '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
    }[character]));
}

function initials(person) {
    if (!person || !person.fullName) return '?';
    return person.fullName
        .trim()
        .split(/\s+/)
        .slice(0, 2)
        .map(part => part[0].toUpperCase())
        .join('');
}

function statusLabel(key) {
    return (STATUSES.find(status => status.key === key) || STATUSES[0]).label;
}

function formatDate(isoDate) {
    if (!isoDate) return '';
    const date = new Date(`${isoDate}T00:00:00`);
    return date.toLocaleDateString(undefined, { day: '2-digit', month: 'short' });
}

function debounce(fn, delay = 300) {
    let timer;
    return (...args) => {
        clearTimeout(timer);
        timer = setTimeout(() => fn(...args), delay);
    };
}

function reducedMotion() {
    return typeof window.matchMedia === 'function'
        && window.matchMedia('(prefers-reduced-motion: reduce)').matches;
}

/** Count up to a value instead of snapping, so stats feel alive. */
function animateNumber(element, to, from = 0) {
    const target = Number(to) || 0;
    const start = Number(from) || 0;
    element.dataset.value = String(target);

    if (reducedMotion() || start === target || typeof performance === 'undefined') {
        element.textContent = String(target);
        return;
    }

    const startedAt = performance.now();
    const duration = 520;

    const step = now => {
        const progress = Math.min(1, (now - startedAt) / duration);
        const eased = 1 - Math.pow(1 - progress, 3);
        element.textContent = String(Math.round(start + (target - start) * eased));
        if (progress < 1) requestAnimationFrame(step);
        else element.textContent = String(target);
    };

    requestAnimationFrame(step);
}

let toastTimer;
function showToast(message, type = 'info') {
    const toast = $('#toast');
    if (!toast) return;
    toast.textContent = message;
    toast.className = `toast ${type}`;
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => toast.classList.add('hidden'), 3600);
}

/* -------------------------------------------------------------- 03. icons */

const ICO = {
    layers: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="m12 3 8 4.5-8 4.5-8-4.5Z"/><path d="m4 12 8 4.5 8-4.5"/><path d="m4 16.5 8 4.5 8-4.5"/></svg>',
    circle: '<svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="12" cy="12" r="8"/></svg>',
    clock: '<svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="12" cy="12" r="8.2"/><path d="M12 7.5V12l3 1.8"/></svg>',
    eye: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M2.5 12S6 6 12 6s9.5 6 9.5 6-3.5 6-9.5 6-9.5-6-9.5-6Z"/><circle cx="12" cy="12" r="2.6"/></svg>',
    checkCircle: '<svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="12" cy="12" r="8.4"/><path d="m8.4 12.3 2.4 2.4 4.8-5"/></svg>',
    alert: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 4.5 21 20H3Z"/><path d="M12 10v4M12 17.2v.1"/></svg>',
    calendar: '<svg viewBox="0 0 24 24" aria-hidden="true"><rect x="3.5" y="5.5" width="17" height="15" rx="3"/><path d="M8 3.5v3M16 3.5v3M3.5 10h17"/></svg>',
    trash: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 7h16M9 7V5a1 1 0 0 1 1-1h4a1 1 0 0 1 1 1v2"/><path d="M6 7v12a2 2 0 0 0 2 2h8a2 2 0 0 0 2-2V7"/><path d="M10 11v6M14 11v6"/></svg>'
};

/* --------------------------------------------------------- 04. api client */

async function api(path, { method = 'GET', body, auth = true } = {}) {
    const headers = {};
    if (body !== undefined) headers['Content-Type'] = 'application/json';
    if (auth && state.token) headers.Authorization = `Bearer ${state.token}`;

    const response = await fetch(`${API_BASE}${path}`, {
        method,
        headers,
        body: body === undefined ? undefined : JSON.stringify(body)
    });

    if (response.status === 401 && auth) {
        logout('Your session expired. Please sign in again.');
        throw new Error('Session expired');
    }

    const text = await response.text();
    const data = text ? JSON.parse(text) : null;

    if (!response.ok) {
        let message = (data && data.message) || `Request failed (${response.status})`;
        if (data && data.fieldErrors) {
            message = Object.entries(data.fieldErrors)
                .map(([field, error]) => `${field}: ${error}`)
                .join(' · ');
        }
        throw new Error(message);
    }

    return data;
}

/* ---------------------------------------------------------------- 05. theme */

function currentTheme() {
    return document.documentElement.dataset.theme === 'dark' ? 'dark' : 'light';
}

function applyTheme(theme, persist) {
    document.documentElement.dataset.theme = theme;

    const meta = document.querySelector('meta[name="theme-color"]');
    if (meta) meta.setAttribute('content', theme === 'dark' ? '#070912' : '#f5f6fb');

    const toggle = $('#theme-toggle');
    if (toggle) toggle.setAttribute('aria-pressed', String(theme === 'dark'));

    if (persist) {
        try { localStorage.setItem(THEME_KEY, theme); } catch (ignored) { /* private mode */ }
    }
}

function toggleTheme() {
    applyTheme(currentTheme() === 'dark' ? 'light' : 'dark', true);
}

/* --------------------------------------------------------- 06. authentication */

function showAuthScreen() {
    $('#app').classList.add('hidden');
    $('#auth-screen').classList.remove('hidden');
}

function showApp() {
    $('#auth-screen').classList.add('hidden');
    $('#app').classList.remove('hidden');

    const user = state.user;
    $('#current-user').innerHTML =
        `<span class="avatar">${escapeHtml(initials(user))}</span>` +
        `<span>${escapeHtml(user.fullName)}</span>`;
}

function logout(message) {
    localStorage.removeItem(TOKEN_KEY);
    state.token = null;
    state.user = null;
    state.projects = [];
    state.project = null;
    state.tasks = [];
    state.lastStats = null;
    showAuthScreen();
    if (message) showToast(message, 'error');
}

async function handleLogin(event) {
    event.preventDefault();

    const button = $('#login-submit');
    const email = $('#login-email').value.trim();
    const password = $('#login-password').value;

    if (!email || !password) {
        showToast('Please enter your email and password', 'error');
        return;
    }

    button.disabled = true;
    button.classList.add('loading');

    try {
        const result = await api('/auth/login', {
            method: 'POST',
            auth: false,
            body: { email, password }
        });
        state.token = result.token;
        state.user = result.user;
        localStorage.setItem(TOKEN_KEY, result.token);
        showApp();
        await loadProjects();
        showToast(`Signed in as ${result.user.fullName}`, 'success');
    } catch (error) {
        showToast(error.message, 'error');
    } finally {
        button.disabled = false;
        button.classList.remove('loading');
    }
}

async function handleRegister(event) {
    event.preventDefault();

    const button = $('#register-submit');
    const body = {
        fullName: $('#register-name').value.trim(),
        email: $('#register-email').value.trim(),
        password: $('#register-password').value
    };

    button.disabled = true;
    button.classList.add('loading');

    try {
        const result = await api('/auth/register', { method: 'POST', auth: false, body });
        state.token = result.token;
        state.user = result.user;
        localStorage.setItem(TOKEN_KEY, result.token);
        showApp();
        await loadProjects();
        showToast('Account created. Welcome to TaskFlow!', 'success');
    } catch (error) {
        showToast(error.message, 'error');
    } finally {
        button.disabled = false;
        button.classList.remove('loading');
    }
}

function toggleAuthMode(showRegister) {
    $('#login-form').classList.toggle('hidden', showRegister);
    $('#register-form').classList.toggle('hidden', !showRegister);
    $('#auth-title').textContent = showRegister ? 'Create your account' : 'Welcome back';
    $('#auth-subtitle').textContent = showRegister
        ? 'It takes 10 seconds — no email confirmation needed.'
        : 'Sign in to manage your projects and tasks.';
    $('#switch-text').textContent = showRegister ? 'Already have an account?' : 'New here?';
    $('#switch-link').textContent = showRegister ? 'Sign in' : 'Create an account';
}

/* -------------------------------------------------------------- 07. projects */

async function loadProjects() {
    const search = $('#project-search').value.trim();
    const query = new URLSearchParams({ size: '100', sort: 'createdAt,desc' });
    if (search) query.set('search', search);

    try {
        const page = await api(`/projects?${query}`);
        state.projects = page.content;
    } catch (error) {
        showToast(error.message, 'error');
        return;
    }

    renderProjectList();

    const stillExists = state.project && state.projects.some(item => item.id === state.project.id);
    if (!stillExists) {
        if (state.projects.length > 0) {
            await openProject(state.projects[0].id);
        } else {
            closeProject();
        }
    }
}

function renderProjectList() {
    const list = $('#project-list');

    if (state.projects.length === 0) {
        list.innerHTML = '<li class="column-empty">No projects yet.<br/>Click “New” to create one.</li>';
        return;
    }

    list.innerHTML = state.projects.map((project, index) => `
        <li class="project-item ${state.project && state.project.id === project.id ? 'active' : ''}"
            data-project-id="${project.id}"
            style="animation-delay:${index * 35}ms"
            tabindex="0"
            role="button">
            <span class="project-dot"></span>
            <span class="project-name" title="${escapeHtml(project.name)}">${escapeHtml(project.name)}</span>
            <span class="project-count">${project.taskCount}</span>
        </li>
    `).join('');
}

async function openProject(projectId) {
    renderBoardSkeleton();

    try {
        const [project, tasks, stats] = await Promise.all([
            api(`/projects/${projectId}`),
            api(`/projects/${projectId}/tasks?${taskQuery()}`),
            api(`/projects/${projectId}/tasks/stats`)
        ]);

        state.project = project;
        state.tasks = tasks.content;
        state.lastStats = null;

        renderProjectList();
        renderProjectHeader(project);
        renderStats(stats);
        renderBoard();
    } catch (error) {
        showToast(error.message, 'error');
    }
}

function closeProject() {
    state.project = null;
    state.tasks = [];
    state.lastStats = null;
    $('#project-view').classList.add('hidden');
    $('#empty-state').classList.remove('hidden');
}

function renderProjectHeader(project) {
    $('#empty-state').classList.add('hidden');
    $('#project-view').classList.remove('hidden');

    $('#project-title').textContent = project.name;
    $('#project-desc').textContent = project.description || 'No description yet.';

    const people = [project.owner, ...(project.members || [])].filter(Boolean);
    const unique = [];
    people.forEach(person => {
        if (!unique.some(existing => existing.id === person.id)) unique.push(person);
    });

    const avatars = unique.map((person, index) => `
        <span class="avatar ${index === 0 ? 'avatar-owner' : ''}"
              title="${escapeHtml(person.fullName)}${index === 0 ? ' (owner)' : ''}">
            ${escapeHtml(initials(person))}
        </span>
    `).join('');

    const note = `<span class="members-note">${unique.length} member${unique.length === 1 ? '' : 's'}</span>`;

    $('#project-members').innerHTML = avatars + note;
}

/* ----------------------------------------------------------------- 08. stats */

const STAT_CARDS = [
    { key: 'total', label: 'Total', icon: ICO.layers },
    { key: 'todo', label: 'To do', icon: ICO.circle },
    { key: 'inProgress', label: 'In progress', icon: ICO.clock },
    { key: 'inReview', label: 'In review', icon: ICO.eye },
    { key: 'done', label: 'Done', icon: ICO.checkCircle, className: 'good' },
    { key: 'overdue', label: 'Overdue', icon: ICO.alert, className: 'alert' }
];

function renderStats(stats) {
    const previous = state.lastStats || {};

    $('#stats').innerHTML = STAT_CARDS.map((card, index) => {
        const isAlert = card.key === 'overdue' && stats.overdue > 0;
        const className = isAlert ? 'alert' : (card.className || '');
        return `
            <article class="stat ${className}" style="--i:${index}">
                <span class="stat-ico">${card.icon}</span>
                <span class="stat-body">
                    <span class="stat-value" data-key="${card.key}">0</span>
                    <span class="stat-label">${card.label}</span>
                </span>
            </article>
        `;
    }).join('');

    STAT_CARDS.forEach(card => {
        const element = $(`.stat-value[data-key="${card.key}"]`);
        if (!element) return;
        const value = Number(stats[card.key]) || 0;
        animateNumber(element, value, previous[card.key] ?? 0);
    });

    const percent = stats.total > 0 ? Math.round((stats.done / stats.total) * 100) : 0;
    const fill = $('#completion-fill');
    const text = $('#completion-text');
    if (fill) fill.style.width = `${percent}%`;
    if (text) text.textContent = `${percent}%`;

    state.lastStats = { ...stats };
}

/* ----------------------------------------------------------- 09. tasks/board */

function taskQuery() {
    const query = new URLSearchParams({ size: '100', sort: 'createdAt,desc' });
    if (state.filters.search) query.set('search', state.filters.search);
    if (state.filters.priority) query.set('priority', state.filters.priority);
    if (state.filters.status) query.set('status', state.filters.status);
    return query.toString();
}

async function loadTasks() {
    if (!state.project) return;

    try {
        const [page, stats] = await Promise.all([
            api(`/projects/${state.project.id}/tasks?${taskQuery()}`),
            api(`/projects/${state.project.id}/tasks/stats`)
        ]);
        state.tasks = page.content;
        renderStats(stats);
        renderBoard();
    } catch (error) {
        showToast(error.message, 'error');
    }
}

function renderBoardSkeleton() {
    const board = $('#board');
    if (!board) return;
    $('#empty-state').classList.add('hidden');
    $('#project-view').classList.remove('hidden');

    board.innerHTML = Array.from({ length: 4 }, () => `
        <div class="skeleton-column">
            <div class="sk sk-head"></div>
            ${'<div class="sk-card"><div class="sk sk-line"></div><div class="sk sk-line short"></div></div>'.repeat(2)}
        </div>
    `).join('');
}

function renderBoard() {
    const visibleStatuses = state.filters.status
        ? STATUSES.filter(status => status.key === state.filters.status)
        : STATUSES;

    let index = 0;

    $('#board').innerHTML = visibleStatuses.map(status => {
        const tasks = state.tasks.filter(task => task.status === status.key);

        const cards = tasks.length
            ? tasks.map(task => taskCardHtml(task, index++)).join('')
            : '<div class="column-empty">Drop a task here</div>';

        return `
            <section class="column" data-status="${status.key}">
                <div class="column-head">
                    <span class="column-title">
                        <span class="column-dot"></span>${escapeHtml(status.label)}
                    </span>
                    <span class="column-count">${tasks.length}</span>
                </div>
                ${cards}
            </section>
        `;
    }).join('');
}

function taskCardHtml(task, index) {
    const assignee = task.assignee
        ? `<span class="avatar" title="${escapeHtml(task.assignee.fullName)}">${escapeHtml(initials(task.assignee))}</span>`
        : '<span class="members-note">Unassigned</span>';

    const due = task.dueDate
        ? `<span class="due ${task.overdue ? 'overdue' : ''}">${ICO.calendar}${escapeHtml(formatDate(task.dueDate))}${task.overdue ? ' · late' : ''}</span>`
        : '<span></span>';

    const description = task.description
        ? `<p class="task-desc">${escapeHtml(task.description)}</p>`
        : '';

    const statusOptions = STATUSES.map(status =>
        `<option value="${status.key}" ${status.key === task.status ? 'selected' : ''}>${escapeHtml(status.label)}</option>`
    ).join('');

    return `
        <article class="task-card" data-task-id="${task.id}" data-priority="${task.priority}"
                 style="--i:${index}" draggable="true">
            <div class="task-top">
                <span class="badge badge-${task.priority}">${task.priority}</span>
                <button class="icon-btn" data-action="delete-task" title="Delete task" aria-label="Delete task">
                    ${ICO.trash}
                </button>
            </div>
            <h4 class="task-title">${escapeHtml(task.title)}</h4>
            ${description}
            <div class="task-meta">
                ${due}
                ${assignee}
            </div>
            <select class="status-select" data-action="change-status" aria-label="Change status">
                ${statusOptions}
            </select>
        </article>
    `;
}

async function handleBoardClick(event) {
    const button = event.target.closest('[data-action="delete-task"]');
    if (!button) return;

    const card = button.closest('[data-task-id]');
    const taskId = Number(card.dataset.taskId);
    if (!taskId) return;

    if (!window.confirm('Delete this task?')) return;

    // Collapse the card before the request so the removal feels instant.
    card.style.transition = 'opacity .2s, transform .2s';
    card.style.opacity = '0';
    card.style.transform = 'scale(.94)';

    try {
        await api(`/tasks/${taskId}`, { method: 'DELETE' });
        showToast('Task deleted', 'success');
        await refreshProject();
    } catch (error) {
        showToast(error.message, 'error');
        await refreshProject();
    }
}

async function handleStatusChange(event) {
    const select = event.target.closest('[data-action="change-status"]');
    if (!select) return;

    const card = select.closest('[data-task-id]');
    const taskId = Number(card.dataset.taskId);
    const status = select.value;

    try {
        await api(`/tasks/${taskId}`, { method: 'PATCH', body: { status } });
        showToast(`Moved to “${statusLabel(status)}”`, 'success');
        await refreshProject();
    } catch (error) {
        showToast(error.message, 'error');
        await refreshProject();
    }
}

async function refreshProject() {
    if (!state.project) return;

    try {
        const [project, tasksPage, stats] = await Promise.all([
            api(`/projects/${state.project.id}`),
            api(`/projects/${state.project.id}/tasks?${taskQuery()}`),
            api(`/projects/${state.project.id}/tasks/stats`)
        ]);
        state.project = project;
        state.tasks = tasksPage.content;
        renderProjectList();
        renderProjectHeader(project);
        renderStats(stats);
        renderBoard();
    } catch (error) {
        showToast(error.message, 'error');
    }
}

/* ----------------------------------------------------- 10. drag and drop */

let draggingTaskId = null;

function clearDropTargets() {
    $$('.column').forEach(column => column.classList.remove('drop-target'));
}

function onDragStart(event) {
    const card = event.target.closest('.task-card');
    if (!card) return;

    draggingTaskId = Number(card.dataset.taskId);
    card.classList.add('dragging');

    if (event.dataTransfer) {
        event.dataTransfer.effectAllowed = 'move';
        try { event.dataTransfer.setData('text/plain', String(draggingTaskId)); } catch (ignored) { /* IE */ }
    }
}

function onDragOver(event) {
    const column = event.target.closest('.column');
    if (!column || draggingTaskId === null) return;

    event.preventDefault();
    if (event.dataTransfer) event.dataTransfer.dropEffect = 'move';

    $$('.column').forEach(other => other.classList.toggle('drop-target', other === column));
}

function onDragEnd(event) {
    const card = event.target.closest('.task-card');
    if (card) card.classList.remove('dragging');
    clearDropTargets();
    draggingTaskId = null;
}

async function onDrop(event) {
    const column = event.target.closest('.column');
    if (!column || draggingTaskId === null) return;

    event.preventDefault();

    const taskId = draggingTaskId;
    const status = column.dataset.status;
    draggingTaskId = null;
    clearDropTargets();

    const task = state.tasks.find(item => item.id === taskId);
    if (!task || task.status === status) return;

    // Optimistic update: move the card instantly, then confirm with the API.
    task.status = status;
    renderBoard();

    try {
        await api(`/tasks/${taskId}`, { method: 'PATCH', body: { status } });
        showToast(`Moved to “${statusLabel(status)}”`, 'success');
        await refreshProject();
    } catch (error) {
        showToast(error.message, 'error');
        await refreshProject();
    }
}

/* --------------------------------------------------------------- 11. modals */

function openModal(modalId) {
    $(`#${modalId}`).classList.remove('hidden');
}

function closeModal(modalId) {
    $(`#${modalId}`).classList.add('hidden');
}

function closeAllModals() {
    $$('.modal-backdrop').forEach(modal => modal.classList.add('hidden'));
}

function openProjectModal() {
    $('#project-name').value = '';
    $('#project-description').value = '';
    openModal('project-modal');
    setTimeout(() => $('#project-name').focus(), 60);
}

function openTaskModal() {
    if (!state.project) {
        showToast('Select a project first', 'error');
        return;
    }

    $('#task-title').value = '';
    $('#task-description').value = '';
    $('#task-priority').value = 'MEDIUM';
    $('#task-status').value = 'TODO';
    $('#task-due').value = '';

    const people = [state.project.owner, ...(state.project.members || [])].filter(Boolean);
    const seen = new Set();
    const options = ['<option value="">Unassigned</option>'];

    people.forEach(person => {
        if (seen.has(person.id)) return;
        seen.add(person.id);
        options.push(`<option value="${person.id}">${escapeHtml(person.fullName)}</option>`);
    });

    $('#task-assignee').innerHTML = options.join('');
    openModal('task-modal');
    setTimeout(() => $('#task-title').focus(), 60);
}

async function handleProjectSubmit(event) {
    event.preventDefault();

    const name = $('#project-name').value.trim();
    const description = $('#project-description').value.trim();

    if (!name) {
        showToast('Project name is required', 'error');
        return;
    }

    const body = { name };
    if (description) body.description = description;

    try {
        const project = await api('/projects', { method: 'POST', body });
        closeModal('project-modal');
        showToast('Project created', 'success');

        const search = $('#project-search');
        if (search.value) search.value = '';

        await loadProjects();
        await openProject(project.id);
    } catch (error) {
        showToast(error.message, 'error');
    }
}

async function handleTaskSubmit(event) {
    event.preventDefault();

    if (!state.project) {
        showToast('Select a project first', 'error');
        return;
    }

    const title = $('#task-title').value.trim();
    if (!title) {
        showToast('Task title is required', 'error');
        return;
    }

    const body = {
        title,
        status: $('#task-status').value,
        priority: $('#task-priority').value
    };

    const description = $('#task-description').value.trim();
    if (description) body.description = description;

    const dueDate = $('#task-due').value;
    if (dueDate) body.dueDate = dueDate;

    const assigneeId = $('#task-assignee').value;
    if (assigneeId) body.assigneeId = Number(assigneeId);

    try {
        await api(`/projects/${state.project.id}/tasks`, { method: 'POST', body });
        closeModal('task-modal');
        showToast('Task created', 'success');
        await refreshProject();
    } catch (error) {
        showToast(error.message, 'error');
    }
}

async function deleteCurrentProject() {
    if (!state.project) return;

    const name = state.project.name;
    if (!window.confirm(`Delete “${name}” and all of its tasks?`)) return;

    try {
        await api(`/projects/${state.project.id}`, { method: 'DELETE' });
        state.project = null;
        closeProject();
        showToast('Project deleted', 'success');
        await loadProjects();
    } catch (error) {
        showToast(error.message, 'error');
    }
}

/* ---------------------------------------------------------------- 12. events */

function isTyping(element) {
    if (!element) return false;
    const tag = element.tagName;
    return tag === 'INPUT' || tag === 'TEXTAREA' || tag === 'SELECT' || element.isContentEditable;
}

function bindEvents() {
    $('#login-form').addEventListener('submit', handleLogin);
    $('#register-form').addEventListener('submit', handleRegister);

    $('#switch-link').addEventListener('click', event => {
        event.preventDefault();
        const registerVisible = !$('#register-form').classList.contains('hidden');
        toggleAuthMode(!registerVisible);
    });

    $$('[data-demo]').forEach(button => {
        button.addEventListener('click', () => {
            const [email, password] = button.dataset.demo.split('|');
            toggleAuthMode(false);
            $('#login-email').value = email;
            $('#login-password').value = password;
            $('#login-form').requestSubmit();
        });
    });

    $('#theme-toggle').addEventListener('click', toggleTheme);
    $('#logout-btn').addEventListener('click', () => logout('Signed out'));

    $('#new-project-btn').addEventListener('click', openProjectModal);
    $$('[data-open-new-project]').forEach(button =>
        button.addEventListener('click', openProjectModal));

    $('#new-task-btn').addEventListener('click', openTaskModal);
    $('#delete-project-btn').addEventListener('click', deleteCurrentProject);

    $('#project-form').addEventListener('submit', handleProjectSubmit);
    $('#task-form').addEventListener('submit', handleTaskSubmit);

    $$('[data-close-modal]').forEach(button => {
        button.addEventListener('click', closeAllModals);
    });

    $$('.modal-backdrop').forEach(backdrop => {
        backdrop.addEventListener('click', event => {
            if (event.target === backdrop) closeAllModals();
        });
    });

    // Project list: click and keyboard activation
    $('#project-list').addEventListener('click', event => {
        const item = event.target.closest('[data-project-id]');
        if (item) openProject(Number(item.dataset.projectId));
    });

    $('#project-list').addEventListener('keydown', event => {
        if (event.key !== 'Enter' && event.key !== ' ') return;
        const item = event.target.closest('[data-project-id]');
        if (!item) return;
        event.preventDefault();
        openProject(Number(item.dataset.projectId));
    });

    $('#project-search').addEventListener('input', debounce(loadProjects, 300));

    $('#task-search').addEventListener('input', debounce(() => {
        state.filters.search = $('#task-search').value.trim();
        loadTasks();
    }, 300));

    $('#filter-priority').addEventListener('change', () => {
        state.filters.priority = $('#filter-priority').value;
        loadTasks();
    });

    $('#filter-status').addEventListener('change', () => {
        state.filters.status = $('#filter-status').value;
        loadTasks();
    });

    // Board interactions
    $('#board').addEventListener('click', handleBoardClick);
    $('#board').addEventListener('change', handleStatusChange);
    $('#board').addEventListener('dragstart', onDragStart);
    $('#board').addEventListener('dragover', onDragOver);
    $('#board').addEventListener('dragend', onDragEnd);
    $('#board').addEventListener('drop', onDrop);

    // Global keyboard shortcuts
    document.addEventListener('keydown', event => {
        if (event.key === 'Escape') {
            closeAllModals();
            return;
        }
        if (isTyping(event.target) || event.metaKey || event.ctrlKey || event.altKey) return;

        if (event.key === 'n' && state.project) {
            event.preventDefault();
            openTaskModal();
        } else if (event.key === 't') {
            event.preventDefault();
            toggleTheme();
        } else if (event.key === '/') {
            event.preventDefault();
            (state.project ? $('#task-search') : $('#project-search')).focus();
        }
    });
}

/* ------------------------------------------------------------------ 13. boot */

async function boot() {
    bindEvents();
    applyTheme(currentTheme(), false);

    if (!state.token) {
        showAuthScreen();
        return;
    }

    try {
        state.user = await api('/auth/me');
        showApp();
        await loadProjects();
    } catch {
        logout();
    }
}

document.addEventListener('DOMContentLoaded', boot);

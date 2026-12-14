(() => {
  'use strict';

  // ---------------------------------------------------------------------------------------------- basics

  const $ = (selector, root = document) => root.querySelector(selector);
  const main = $('#main');
  const TOKEN_KEY = 'hackhubToken';

  const state = {
    token: sessionStorage.getItem(TOKEN_KEY),
    account: null,
    explore: { page: 0, size: 10, status: '', name: '', online: '', after: '', before: '' },
    heroAnimated: false
  };

  /** Builds DOM nodes. Text is always inserted as text, never parsed as HTML. */
  function h(tag, props, ...children) {
    const node = document.createElement(tag);
    if (props) {
      for (const [key, value] of Object.entries(props)) {
        if (value === null || value === undefined || value === false) continue;
        if (key === 'class') node.className = value;
        else if (key === 'dataset') Object.assign(node.dataset, value);
        else if (key === 'style') node.setAttribute('style', value);
        else if (key.startsWith('on') && typeof value === 'function') node.addEventListener(key.slice(2).toLowerCase(), value);
        else if (['value', 'checked', 'disabled', 'selected'].includes(key)) node[key] = value;
        else node.setAttribute(key, value === true ? '' : String(value));
      }
    }
    for (const child of children.flat(Infinity)) {
      if (child === null || child === undefined || child === false) continue;
      node.append(child instanceof Node ? child : document.createTextNode(String(child)));
    }
    return node;
  }

  class ApiError extends Error {
    constructor(status, message) { super(message); this.status = status; }
  }

  async function api(path, { method = 'GET', body } = {}) {
    const headers = new Headers();
    if (body !== undefined) headers.set('Content-Type', 'application/json');
    if (state.token) headers.set('Authorization', `Bearer ${state.token}`);
    const response = await fetch(path, { method, headers, body: body === undefined ? undefined : JSON.stringify(body) });
    let payload = null;
    if (response.status !== 204) {
      const text = await response.text();
      try { payload = text ? JSON.parse(text) : null; } catch { payload = text; }
    }
    if (!response.ok) {
      if (response.status === 401 && state.token) signOut({ silent: true });
      const message = payload && typeof payload === 'object'
        ? (payload.detail || payload.failureReason || payload.title)
        : payload;
      throw new ApiError(response.status, message || `The request failed (${response.status}).`);
    }
    return payload;
  }

  /** Same as api(), but a 404 means "nothing there" instead of an error. */
  async function apiOrNull(path) {
    try { return await api(path); } catch (error) { if (error.status === 404) return null; throw error; }
  }

  function toast(message, { error = false } = {}) {
    const node = $('#toast');
    node.textContent = message;
    node.classList.toggle('error', error);
    node.hidden = false;
    clearTimeout(toast.timer);
    toast.timer = setTimeout(() => { node.hidden = true; }, error ? 6500 : 4000);
  }

  /** Runs an async form action with its submit button disabled; failures are shown, never thrown. */
  async function busy(button, action) {
    if (button) button.disabled = true;
    try { await action(); } catch (error) { toast(error.message, { error: true }); } finally { if (button) button.disabled = false; }
  }

  const formValues = (form) => Object.fromEntries(new FormData(form));

  // ---------------------------------------------------------------------------------------------- formatting

  const LOCALE = 'en-GB';
  const fmtDay = new Intl.DateTimeFormat(LOCALE, { day: 'numeric', month: 'short' });
  const fmtDayYear = new Intl.DateTimeFormat(LOCALE, { day: 'numeric', month: 'short', year: 'numeric' });
  const fmtDayTime = new Intl.DateTimeFormat(LOCALE, { day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit' });
  const rtf = new Intl.RelativeTimeFormat('en', { numeric: 'auto' });

  const toDate = (value) => (value ? new Date(value) : null);
  const day = (value) => (value ? fmtDay.format(toDate(value)) : 'not set');
  const dayYear = (value) => (value ? fmtDayYear.format(toDate(value)) : 'not set');
  const dayTime = (value) => (value ? fmtDayTime.format(toDate(value)) : 'not set');

  function relative(value) {
    const diff = toDate(value).getTime() - Date.now();
    const abs = Math.abs(diff);
    if (abs >= 86_400_000) return rtf.format(Math.round(diff / 86_400_000), 'day');
    if (abs >= 3_600_000) return rtf.format(Math.round(diff / 3_600_000), 'hour');
    return rtf.format(Math.round(diff / 60_000), 'minute');
  }

  function money(value) {
    const amount = Number(value);
    if (!Number.isFinite(amount)) return 'No prize';
    if (amount === 0) return 'No prize';
    return new Intl.NumberFormat(LOCALE, {
      style: 'currency', currency: 'EUR', maximumFractionDigits: Number.isInteger(amount) ? 0 : 2
    }).format(amount);
  }

  const initials = (person) => `${(person.name || person.username || '?')[0]}${(person.surname || '')[0] || ''}`.toUpperCase();
  const fullName = (person) => [person.name, person.surname].filter(Boolean).join(' ') || person.username;

  // ---------------------------------------------------------------------------------------------- the lifecycle

  const PHASES = [
    { status: 'IN_REGISTRATION', key: 'reg', name: 'Registration', short: 'Sign-up', chip: 'Registration open' },
    { status: 'READY_TO_START', key: 'ready', name: 'Ready', chip: 'Starting soon' },
    { status: 'RUNNING', key: 'live', name: 'Live', chip: 'Live now' },
    { status: 'IN_EVALUATION', key: 'judging', name: 'Judging', chip: 'Judging' },
    { status: 'CLOSED', key: 'results', name: 'Results', chip: 'Results' }
  ];
  const phaseIndex = (status) => Math.max(0, PHASES.findIndex((phase) => phase.status === status));
  const phaseOf = (status) => PHASES[phaseIndex(status)];

  const RANKING_RULES = {
    SCORE_DESC_THEN_EARLIEST_SUBMISSION: 'Highest score wins. Ties go to the team that submitted first.',
    SCORE_DESC_THEN_TEAM_REGISTRATION_ORDER: 'Highest score wins. Ties go to the team that registered first.',
    SCORE_DESC_THEN_MINOR_TEAM_SIZE_THEN_EARLIEST_SUBMISSION: 'Highest score wins. Ties go to the smaller team, then to the earliest submission.'
  };

  function registrationOpenNow(hackathon) {
    const window = hackathon.subscriptionDates;
    if (hackathon.status !== 'IN_REGISTRATION' || !window) return false;
    const now = Date.now();
    return now >= toDate(window.startAt).getTime() && now <= toDate(window.endAt).getTime();
  }

  function chipLabel(hackathon) {
    if (hackathon.status === 'IN_REGISTRATION' && hackathon.subscriptionDates) {
      const now = Date.now();
      if (now < toDate(hackathon.subscriptionDates.startAt).getTime()) return 'Registration opens soon';
      if (now > toDate(hackathon.subscriptionDates.endAt).getTime()) return 'Registration closed';
    }
    return phaseOf(hackathon.status).chip;
  }

  /** What happens next for this event, in one sentence. */
  function nextMilestone(hackathon) {
    const now = Date.now();
    const registration = hackathon.subscriptionDates || {};
    const event = hackathon.dates || {};
    switch (hackathon.status) {
      case 'IN_REGISTRATION':
        if (now < toDate(registration.startAt).getTime()) return `Registration opens ${relative(registration.startAt)}`;
        if (now <= toDate(registration.endAt).getTime()) return `Registration closes ${relative(registration.endAt)}`;
        return 'The registration window has ended';
      case 'READY_TO_START':
        return now < toDate(event.startAt).getTime() ? `Starts ${relative(event.startAt)}` : 'Waiting for the organizer to start';
      case 'RUNNING':
        return now < toDate(event.endAt).getTime() ? `Submissions close ${relative(event.endAt)}` : 'Event time is up';
      case 'IN_EVALUATION':
        return 'The judge is scoring the projects';
      default:
        return hackathon.winnerParticipatingTeamId ? 'Winner announced' : 'Final scores are published';
    }
  }

  function chip(hackathon) {
    return h('span', { class: 'chip', dataset: { phase: phaseOf(hackathon.status).key } }, chipLabel(hackathon));
  }

  /** The lifecycle as five stops. With dates for the detail page, with counts for the home page. */
  function rail(hackathon) {
    const current = phaseIndex(hackathon.status);
    const closed = hackathon.status === 'CLOSED';
    const registration = hackathon.subscriptionDates || {};
    const event = hackathon.dates || {};
    const meta = {
      reg: `${day(registration.startAt)} to ${day(registration.endAt)}`,
      ready: 'Teams are locked in',
      live: `${dayTime(event.startAt)} to ${dayTime(event.endAt)}`,
      judging: 'After the event ends',
      results: hackathon.winnerParticipatingTeamId ? 'Winner announced' : 'Final leaderboard'
    };
    const list = h('ol', { class: 'rail', style: `--progress: ${current}`, 'aria-label': 'Hackathon lifecycle' },
      h('li', { class: 'rail-progress', 'aria-hidden': 'true' }),
      PHASES.map((phase, index) => {
        const position = index < current || (closed && index === current) ? 'done' : index === current ? 'current' : 'upcoming';
        return h('li', {
          class: `rail-stop ${position} ${index === current ? 'current' : ''}`,
          dataset: { phase: phase.key },
          'aria-current': index === current ? 'step' : null
        },
        h('span', { class: 'rail-dot', 'aria-hidden': 'true' }),
        railName(phase),
        h('span', { class: 'rail-meta' }, meta[phase.key]));
      }));
    return list;
  }

  function heroRail(counts) {
    const list = h('ol', { class: `rail on-dark ${state.heroAnimated ? '' : 'animate'}`, 'aria-label': 'Hackathons by phase' },
      h('li', { class: 'rail-progress', 'aria-hidden': 'true' }),
      PHASES.map((phase, index) => {
        const count = counts ? counts[phase.status] : null;
        const selected = state.explore.status === phase.status;
        return h('li', { class: 'rail-stop', dataset: { phase: phase.key }, style: `--i: ${index}` },
          h('button', {
            type: 'button',
            'aria-pressed': String(selected),
            onclick: () => {
              state.explore.status = selected ? '' : phase.status;
              state.explore.page = 0;
              renderExplore({ scrollToList: true });
            }
          },
          h('span', { class: 'rail-dot', 'aria-hidden': 'true' }),
          railName(phase),
          h('span', { class: 'rail-count' }, count === null ? '–' : count),
          h('span', { class: 'rail-meta' }, count === 1 ? 'hackathon' : 'hackathons')));
      }));
    state.heroAnimated = true;
    return list;
  }

  function railName(phase) {
    if (!phase.short) return h('span', { class: 'rail-name' }, phase.name);
    return h('span', { class: 'rail-name' },
      h('span', { class: 'long-label' }, phase.name),
      h('span', { class: 'short-label', 'aria-hidden': 'true' }, phase.short));
  }

  function miniRail(hackathon) {
    const current = phaseIndex(hackathon.status);
    return h('span', { class: 'mini-rail', 'aria-hidden': 'true' },
      PHASES.map((_, index) => h('span', { class: index < current ? 'done' : index === current ? 'current' : '' })));
  }

  function eventRow(hackathon, extra) {
    const phase = phaseOf(hackathon.status);
    const place = hackathon.online ? 'online' : (hackathon.location ? `in ${hackathon.location}` : 'in person');
    return h('li', null,
      h('a', { class: 'event-row', href: `#/hackathons/${hackathon.id}`, dataset: { phase: phase.key } },
        h('div', null,
          h('h3', null, hackathon.name),
          h('p', { class: 'event-sub' }, `${hackathon.type}, ${place}`),
          extra || null),
        h('div', { class: 'event-phase' },
          h('strong', null, chipLabel(hackathon)),
          miniRail(hackathon),
          h('span', { class: 'when' }, nextMilestone(hackathon))),
        h('div', { class: 'event-prize' },
          h('strong', null, money(hackathon.prize)),
          h('span', null, `Teams of up to ${hackathon.maxTeamSize}`))));
  }

  // ---------------------------------------------------------------------------------------------- account

  async function refreshProfile() {
    if (!state.token) { state.account = null; renderAccount(); return; }
    try {
      state.account = await api('/api/users/me');
    } catch {
      state.token = null; state.account = null; sessionStorage.removeItem(TOKEN_KEY);
    }
    renderAccount();
  }

  function signOut({ silent = false } = {}) {
    state.token = null;
    state.account = null;
    sessionStorage.removeItem(TOKEN_KEY);
    renderAccount();
    if (!silent) { toast('Signed out.'); route(); }
  }

  function renderAccount() {
    const box = $('#account');
    if (state.account) {
      box.replaceChildren(
        h('div', { class: 'who' },
          h('strong', null, fullName(state.account)),
          h('span', null, state.account.role === 'STAFF' ? 'Staff' : 'Participant')),
        h('button', { class: 'button on-dark small', type: 'button', onclick: () => signOut() }, 'Sign out'));
    } else {
      box.replaceChildren(
        h('button', { class: 'button on-dark small', type: 'button', onclick: () => openAuth('signin') }, 'Sign in'),
        h('button', { class: 'button light small', type: 'button', onclick: () => openAuth('register') }, 'Create account'));
    }
  }

  function setAuthTab(tab) {
    const signIn = tab === 'signin';
    $('#tab-signin').setAttribute('aria-selected', String(signIn));
    $('#tab-register').setAttribute('aria-selected', String(!signIn));
    $('#signin-form').hidden = !signIn;
    $('#register-form').hidden = signIn;
    $('#auth-title').textContent = signIn ? 'Welcome back' : 'Join HackHub';
    $('#auth-error').hidden = true;
  }

  function openAuth(tab) {
    setAuthTab(tab);
    $('#auth-dialog').showModal();
    $(tab === 'signin' ? '#signin-form input' : '#register-form input').focus();
  }

  async function submitAuth(event, path, successMessage) {
    event.preventDefault();
    const form = event.currentTarget;
    const button = form.querySelector('button[type="submit"]');
    button.disabled = true;
    $('#auth-error').hidden = true;
    try {
      const response = await api(path, { method: 'POST', body: formValues(form) });
      state.token = response.accessToken;
      sessionStorage.setItem(TOKEN_KEY, state.token);
      await refreshProfile();
      $('#auth-dialog').close();
      form.reset();
      toast(successMessage);
      route();
    } catch (error) {
      $('#auth-error').textContent = error.message;
      $('#auth-error').hidden = false;
    } finally {
      button.disabled = false;
    }
  }

  // ---------------------------------------------------------------------------------------------- explore

  async function renderExplore({ scrollToList = false } = {}) {
    const filters = state.explore;
    const list = h('ul', { class: 'event-list', 'aria-live': 'polite' },
      [0, 1, 2].map(() => h('li', { class: 'skeleton-row', 'aria-hidden': 'true' })));
    const pager = h('div', { class: 'pagination' });
    const heroRailSlot = h('div', { class: 'hero-rail' }, heroRail(null));

    const field = (labelText, control) => h('label', null, labelText, control);
    const reload = () => { filters.page = 0; renderExplore({ scrollToList: true }); };
    const searchInput = h('input', { type: 'search', value: filters.name, placeholder: 'Climate, fintech, game jam…' });
    const filterForm = h('form', { class: 'filters', role: 'search', onsubmit: (event) => { event.preventDefault(); filters.name = searchInput.value.trim(); reload(); } },
      h('label', { class: 'search' }, 'Search by name', searchInput),
      field('Format', h('select', { onchange: (event) => { filters.online = event.target.value; reload(); } },
        h('option', { value: '', selected: filters.online === '' }, 'Online and in person'),
        h('option', { value: 'true', selected: filters.online === 'true' }, 'Online only'),
        h('option', { value: 'false', selected: filters.online === 'false' }, 'In person only'))),
      field('Starts after', h('input', { type: 'date', value: filters.after, onchange: (event) => { filters.after = event.target.value; reload(); } })),
      field('Starts before', h('input', { type: 'date', value: filters.before, onchange: (event) => { filters.before = event.target.value; reload(); } })),
      h('button', { class: 'button', type: 'submit' }, 'Search'));

    const activePhase = filters.status ? phaseOf(filters.status) : null;
    const signedOutCta = h('button', { class: 'button light', type: 'button', onclick: () => openAuth('register') }, 'Create an account');
    const signedInCta = h('a', { class: 'button light', href: '#/workspace' }, 'Open your workspace');

    main.replaceChildren(
      h('section', { class: 'hero' },
        h('div', { class: 'wrap' },
          h('h1', null, 'From sign-up to scoreboard.'),
          h('p', { class: 'hero-lead' }, 'Find a hackathon, form a team and ship your project before the clock runs out. Organizers, judges and mentors run every phase in the same place.'),
          h('div', { class: 'hero-actions' },
            h('a', { class: 'button on-dark', href: '#hackathons', onclick: (event) => { event.preventDefault(); $('#hackathons').scrollIntoView({ behavior: 'smooth' }); } }, 'Browse hackathons'),
            state.account ? signedInCta : signedOutCta),
          heroRailSlot,
          h('p', { class: 'hero-rail-caption' }, 'Every hackathon moves through these five phases. Select one to see its events.'))),
      h('section', { class: 'section', id: 'hackathons', 'aria-labelledby': 'hackathons-title' },
        h('div', { class: 'wrap' },
          h('div', { class: 'section-head' }, h('h2', { id: 'hackathons-title' }, 'Hackathons')),
          filterForm,
          activePhase ? h('div', { class: 'active-filter' },
            'Showing', h('span', { class: 'chip', dataset: { phase: activePhase.key } }, activePhase.name),
            h('button', { class: 'text-button', type: 'button', onclick: () => { filters.status = ''; reload(); } }, 'Show every phase')) : null,
          list,
          pager)));

    if (scrollToList) $('#hackathons').scrollIntoView();

    // Phase counts for the hero rail: one small query per phase.
    Promise.all(PHASES.map((phase) => api(`/api/hackathons/search?status=${phase.status}&size=1`)
      .then((page) => [phase.status, page.page ? page.page.totalElements : 0])))
      .then((entries) => heroRailSlot.replaceChildren(heroRail(Object.fromEntries(entries))))
      .catch(() => { /* the list below reports API problems */ });

    const params = new URLSearchParams({ page: String(filters.page), size: String(filters.size), sort: 'id,desc' });
    if (filters.status) params.set('status', filters.status);
    if (filters.name) params.set('nameContains', filters.name);
    if (filters.online) params.set('isOnline', filters.online);
    if (filters.after) params.set('startsAfter', filters.after);
    if (filters.before) params.set('startsBefore', filters.before);

    try {
      const page = await api(`/api/hackathons/search?${params}`);
      const items = page.content || [];
      const meta = page.page || { totalPages: 1, number: 0 };
      if (items.length === 0) {
        list.replaceChildren(h('li', { class: 'empty' },
          h('h3', null, 'No hackathons match these filters'),
          h('p', null, 'Clear the search or pick another phase to see more events.'),
          h('button', { class: 'button', type: 'button', onclick: () => { Object.assign(filters, { status: '', name: '', online: '', after: '', before: '' }); reload(); } }, 'Clear filters')));
      } else {
        list.replaceChildren(...items.map((item) => eventRow(item)));
      }
      if (meta.totalPages > 1) {
        pager.replaceChildren(
          h('button', { class: 'button small', type: 'button', disabled: filters.page === 0, onclick: () => { filters.page--; renderExplore({ scrollToList: true }); } }, 'Previous'),
          h('span', null, `Page ${meta.number + 1} of ${meta.totalPages}`),
          h('button', { class: 'button small', type: 'button', disabled: filters.page + 1 >= meta.totalPages, onclick: () => { filters.page++; renderExplore({ scrollToList: true }); } }, 'Next'));
      }
    } catch (error) {
      list.replaceChildren(h('li', { class: 'empty' },
        h('h3', null, 'Hackathons could not be loaded'),
        h('p', null, error.message),
        h('button', { class: 'button', type: 'button', onclick: () => renderExplore() }, 'Try again')));
    }
  }

  // ---------------------------------------------------------------------------------------------- detail

  async function renderDetail(id) {
    main.replaceChildren(h('div', { class: 'wrap section' }, h('div', { class: 'skeleton-row' })));
    let ctx;
    try {
      ctx = await loadDetail(id);
    } catch (error) {
      main.replaceChildren(h('div', { class: 'wrap section' },
        h('div', { class: 'empty' },
          h('h3', null, error.status === 404 ? 'This hackathon does not exist' : 'The hackathon could not be loaded'),
          h('p', null, error.message),
          h('a', { class: 'button', href: '#/' }, 'See all hackathons'))));
      return;
    }

    const { hackathon } = ctx;
    const phase = phaseOf(hackathon.status);
    const place = hackathon.online ? 'Online' : (hackathon.location || 'In person');

    const mainColumn = h('div', null,
      h('section', { class: 'panel', 'aria-labelledby': 'about-title' },
        h('h2', { id: 'about-title' }, 'About this hackathon'),
        h('p', { class: 'rules' }, hackathon.regulation),
        h('dl', { class: 'facts' },
          fact('Prize', money(hackathon.prize)),
          fact('Team size', `Up to ${hackathon.maxTeamSize} people`),
          fact('Where', place),
          fact('What to deliver', hackathon.delivery),
          fact('How the winner is chosen', RANKING_RULES[hackathon.rankingPolicy] || hackathon.rankingPolicy))),
      ctx.leaderboard ? leaderboardPanel(ctx) : null,
      ctx.submissions ? submissionsPanel(ctx) : null,
      ctx.reports ? reportsPanel(ctx) : null,
      ctx.supportRequests ? supportPanel(ctx) : null);

    main.replaceChildren(
      h('section', { class: 'detail-head', dataset: { phase: phase.key } },
        h('div', { class: 'wrap' },
          h('a', { class: 'back-link', href: '#/' }, 'All hackathons'),
          h('div', { class: 'detail-title' }, h('h1', null, hackathon.name), chip(hackathon)),
          h('p', { class: 'detail-sub' }, `${hackathon.type} hackathon, ${hackathon.online ? 'online' : `in ${place}`}`),
          h('div', { class: 'timeline-card', dataset: { phase: phase.key } },
            rail(hackathon),
            h('div', { class: 'countdown' },
              h('strong', null, nextMilestone(hackathon)),
              h('span', null, `Event: ${dayTime(hackathon.dates.startAt)} to ${dayTime(hackathon.dates.endAt)}`))))),
      h('div', { class: 'wrap' },
        h('div', { class: 'detail-body' },
          mainColumn,
          h('aside', null, rolePanel(ctx)))));
  }

  function fact(term, value) {
    return h('div', null, h('dt', null, term), h('dd', null, value));
  }

  async function loadDetail(id) {
    const hackathon = await api(`/api/hackathons/${encodeURIComponent(id)}`);
    const account = state.account;
    const ctx = { hackathon, account, roles: [] };
    const jobs = [];

    if (hackathon.status === 'CLOSED') jobs.push(api(`/api/hackathons/${id}/leaderboard`).then((rows) => { ctx.leaderboard = rows; }));

    if (account && account.role === 'PARTICIPANT') {
      jobs.push(apiOrNull(`/api/hackathons/${id}/participation`).then((value) => { ctx.participation = value; }));
      jobs.push(apiOrNull('/api/teams/mine').then((value) => { ctx.team = value; }));
    }
    if (account && account.role === 'STAFF') {
      if (hackathon.organizer === account.id) ctx.roles.push('Organizer');
      if (hackathon.judge === account.id) ctx.roles.push('Judge');
      if ((hackathon.mentors || []).includes(account.id)) ctx.roles.push('Mentor');
      if (ctx.roles.length) jobs.push(api(`/api/hackathons/${id}/submissions`).then((rows) => { ctx.submissions = rows; }));
      if (ctx.roles.includes('Organizer')) jobs.push(api(`/api/hackathons/${id}/reports`).then((rows) => { ctx.reports = rows; }));
      if (ctx.roles.includes('Mentor')) jobs.push(api(`/api/hackathons/${id}/support-requests`).then((rows) => { ctx.supportRequests = rows; }));
    }
    await Promise.all(jobs);
    return ctx;
  }

  const reloadDetail = (ctx) => renderDetail(ctx.hackathon.id);

  /** The right-hand panel: what the signed-in person can do on this event right now. */
  function rolePanel(ctx) {
    const { hackathon, account } = ctx;
    const panel = h('section', { class: 'panel role-panel', dataset: { phase: phaseOf(hackathon.status).key }, 'aria-labelledby': 'role-title' });

    if (!account) {
      panel.append(
        h('h2', { id: 'role-title' }, 'Take part'),
        h('p', null, registrationOpenNow(hackathon)
          ? `Registration is open until ${dayYear(hackathon.subscriptionDates.endAt)}. Sign in, form a team and register it here.`
          : 'Sign in to follow your team, submit your project and see your results.'),
        h('div', { class: 'actions' },
          h('button', { class: 'button primary', type: 'button', onclick: () => openAuth('signin') }, 'Sign in'),
          h('button', { class: 'button', type: 'button', onclick: () => openAuth('register') }, 'Create an account')));
      return panel;
    }
    return account.role === 'STAFF' ? staffPanel(panel, ctx) : participantPanel(panel, ctx);
  }

  function participantPanel(panel, ctx) {
    const { hackathon, participation, team, account } = ctx;
    panel.append(h('h2', { id: 'role-title' }, 'Your team here'));

    if (participation) {
      const teamName = team && team.id === participation.teamId ? team.name : 'Your team';
      panel.append(h('p', { class: 'status-line' }, `${teamName} is registered since ${dayYear(participation.registeredAt)}.`));
      if (participation.disqualified) {
        panel.append(h('p', { class: 'form-error' }, 'Your team has been disqualified from this hackathon.'));
      } else if (participation.penaltyPoints > 0) {
        panel.append(h('p', { class: 'notice' }, `A mentor report led to a penalty of ${participation.penaltyPoints} points.`));
      }
      if (hackathon.status === 'RUNNING' && !participation.disqualified) {
        panel.append(participation.submitted
          ? h('p', { class: 'status-line' }, 'Your project is submitted. Submissions can’t be changed afterwards.')
          : submissionForm(ctx));
        panel.append(supportRequestForm(ctx));
      } else if (participation.submitted) {
        panel.append(h('p', { class: 'status-line' }, 'Your project is submitted.'));
      }
      if (hackathon.status === 'CLOSED') panel.append(h('p', null, 'The final leaderboard shows where your team placed.'));
      return panel;
    }

    if (!registrationOpenNow(hackathon)) {
      panel.append(h('p', null, hackathon.status === 'IN_REGISTRATION' && Date.now() < toDate(hackathon.subscriptionDates.startAt).getTime()
        ? `Registration opens on ${dayYear(hackathon.subscriptionDates.startAt)}.`
        : 'Your team is not taking part, and registration for this hackathon is closed.'));
      return panel;
    }
    if (!team) {
      panel.append(h('p', null, 'You need a team to register. Create one in your workspace, then come back here.'),
        h('a', { class: 'button primary', href: '#/workspace' }, 'Create a team'));
      return panel;
    }
    if (team.leaderId !== account.id) {
      const leader = team.members.find((member) => member.id === team.leaderId);
      panel.append(h('p', null, `Only your team leader, ${leader ? fullName(leader) : 'the leader'}, can register ${team.name}.`));
      return panel;
    }
    if (team.members.length > hackathon.maxTeamSize) {
      panel.append(h('p', { class: 'notice' }, `${team.name} has ${team.members.length} members; this hackathon allows up to ${hackathon.maxTeamSize}.`));
      return panel;
    }
    panel.append(registrationForm(ctx));
    return panel;
  }

  function registrationForm(ctx) {
    const { hackathon, team } = ctx;
    const form = h('form', { class: 'stack-form' },
      h('p', null, `Register ${team.name} with its ${team.members.length} current ${team.members.length === 1 ? 'member' : 'members'}. People who join the team later won’t take part in this event.`),
      h('label', null, 'Contact email for the organizers', h('input', { name: 'contactEmail', type: 'email', required: true, maxlength: 254 })),
      h('label', null, 'How should we pay the prize?',
        h('select', { name: 'payoutMethod', required: true },
          h('option', { value: 'IBAN' }, 'Bank transfer (IBAN)'),
          h('option', { value: 'PAYPAL' }, 'PayPal'),
          h('option', { value: 'STRIPE_ACCOUNT' }, 'Stripe connected account'))),
      h('label', null, 'IBAN, PayPal email or Stripe account id', h('input', { name: 'payoutRef', required: true, maxlength: 300 }),
        h('span', { class: 'hint' }, 'Only used if your team wins. Stripe ids start with acct_.')),
      h('button', { class: 'button primary', type: 'submit' }, 'Register team'));
    form.addEventListener('submit', (event) => {
      event.preventDefault();
      busy(form.querySelector('[type="submit"]'), async () => {
        await api(`/api/hackathons/${hackathon.id}/register`, { method: 'POST', body: formValues(form) });
        toast(`${team.name} is registered.`);
        reloadDetail(ctx);
      });
    });
    return form;
  }

  function submissionForm(ctx) {
    const form = h('form', { class: 'stack-form' },
      h('h3', null, 'Submit your project'),
      h('label', null, 'What did you build?', h('textarea', { name: 'response', required: true, maxlength: 10000 })),
      h('label', null, 'Repository or demo link', h('input', { name: 'responseURL', type: 'url', required: true, maxlength: 500, placeholder: 'https://' })),
      h('p', { class: 'hint' }, 'You can submit once. Ties may be decided by submission time.'),
      h('button', { class: 'button primary', type: 'submit' }, 'Submit project'));
    form.addEventListener('submit', (event) => {
      event.preventDefault();
      busy(form.querySelector('[type="submit"]'), async () => {
        await api(`/api/hackathons/${ctx.hackathon.id}/submissions`, { method: 'POST', body: formValues(form) });
        toast('Project submitted.');
        reloadDetail(ctx);
      });
    });
    return form;
  }

  function supportRequestForm(ctx) {
    const form = h('form', { class: 'stack-form' },
      h('label', null, 'Title', h('input', { name: 'title', required: true, maxlength: 150 })),
      h('label', null, 'What do you need help with?', h('textarea', { name: 'description', required: true, maxlength: 2000 })),
      h('label', null, 'Urgency', urgencySelect()),
      h('button', { class: 'button', type: 'submit' }, 'Ask the mentors'));
    form.addEventListener('submit', (event) => {
      event.preventDefault();
      busy(form.querySelector('[type="submit"]'), async () => {
        await api(`/api/hackathons/${ctx.hackathon.id}/support-requests`, { method: 'POST', body: formValues(form) });
        form.reset();
        toast('Your request was sent to the mentors.');
      });
    });
    return h('details', null, h('summary', { class: 'text-button' }, 'Need help from a mentor?'), form);
  }

  function urgencySelect() {
    return h('select', { name: 'urgency', required: true },
      h('option', { value: 'LOW' }, 'Low'),
      h('option', { value: 'MEDIUM', selected: true }, 'Medium'),
      h('option', { value: 'HIGH' }, 'High'));
  }

  function staffPanel(panel, ctx) {
    const { hackathon, roles } = ctx;
    panel.append(h('h2', { id: 'role-title' }, 'Your role'));
    if (!roles.length) {
      panel.append(h('p', null, 'You are not on the staff of this hackathon, so there is nothing to manage here.'));
      return panel;
    }
    panel.append(h('div', { class: 'role-tags' }, roles.map((role) => h('span', { class: 'chip neutral' }, role))));

    const isOrganizer = roles.includes('Organizer');
    const isJudge = roles.includes('Judge');
    const step = (text, label, path, doneMessage) => {
      const button = h('button', { class: 'button primary', type: 'button' }, label);
      button.addEventListener('click', () => busy(button, async () => {
        const result = await api(`/api/hackathons/${hackathon.id}/${path}`, { method: 'POST' });
        toast(typeof doneMessage === 'function' ? doneMessage(result) : doneMessage);
        reloadDetail(ctx);
      }));
      panel.append(h('p', null, text), h('div', { class: 'actions' }, button));
    };

    switch (hackathon.status) {
      case 'IN_REGISTRATION':
        if (isOrganizer) step(`Registration window: ${day(hackathon.subscriptionDates.startAt)} to ${dayYear(hackathon.subscriptionDates.endAt)}. Closing it locks in the registered teams.`,
          'Close registration', 'close-registration', 'Registration closed.');
        break;
      case 'READY_TO_START':
        if (isOrganizer) step(`The event can start from ${dayTime(hackathon.dates.startAt)}.`, 'Start the event', 'start', 'The event is live.');
        break;
      case 'RUNNING':
        if (isJudge) step(`Judging can open once the event ends, ${dayTime(hackathon.dates.endAt)}.`, 'Open judging', 'start-evaluation', 'Judging is open.');
        break;
      case 'IN_EVALUATION':
        if (isJudge) step('Publish the results once every submission has a score. The leaderboard becomes public.',
          'Publish results', 'evaluations/confirm', 'Results published.');
        break;
      case 'CLOSED':
        if (isOrganizer && !hackathon.winnerParticipatingTeamId) {
          step('Declare the team ranked first as the winner.', 'Declare the winner', 'declare-winner', 'Winner declared.');
        } else if (isOrganizer && hackathon.prizeStatus !== 'PAID') {
          step(hackathon.prizeStatus === 'FAILED'
            ? 'The last prize payment failed. Check the team’s payout details and try again.'
            : `Send the ${money(hackathon.prize)} prize to the winning team.`,
          hackathon.prizeStatus === 'FAILED' ? 'Retry the payment' : 'Pay the prize', 'prize-payout',
          (result) => `Prize paid. Reference ${result.providerRef}.`);
        } else if (hackathon.prizeStatus === 'PAID') {
          panel.append(h('p', { class: 'status-line' }, 'The prize has been paid.'));
        }
        break;
      default:
        break;
    }
    const openReports = (ctx.reports || []).filter((report) => !report.resolved).length;
    if (isOrganizer && openReports && (hackathon.status === 'RUNNING' || hackathon.status === 'IN_EVALUATION')) {
      panel.append(h('p', { class: 'status-line' }, `${openReports} mentor ${openReports === 1 ? 'report is' : 'reports are'} waiting for your decision below.`));
    } else if (panel.querySelectorAll('.actions').length === 0 && hackathon.status !== 'CLOSED') {
      panel.append(h('p', { class: 'meta' }, 'Nothing for you to do in this phase.'));
    }
    return panel;
  }

  function leaderboardPanel(ctx) {
    const rows = ctx.leaderboard;
    const panel = h('section', { class: 'panel', 'aria-labelledby': 'leaderboard-title' },
      h('div', { class: 'panel-head' }, h('h2', { id: 'leaderboard-title' }, 'Final leaderboard'),
        h('p', null, 'Final score = judge’s score minus penalties.')));
    if (!rows.length) {
      panel.append(h('p', null, 'No team had an evaluated submission.'));
      return panel;
    }
    panel.append(h('div', { class: 'table-wrap' }, h('table', null,
      h('thead', null, h('tr', null, h('th', { scope: 'col' }, 'Rank'), h('th', { scope: 'col' }, 'Team'),
        h('th', { scope: 'col', class: 'num' }, 'Score'), h('th', { scope: 'col', class: 'num' }, 'Penalty'), h('th', { scope: 'col', class: 'num' }, 'Final'))),
      h('tbody', null, rows.map((row) => h('tr', { class: row.winner ? 'winner' : null },
        h('td', { class: 'rank' }, row.rank),
        h('td', null, row.teamName, row.winner ? h('span', { class: 'winner-badge' }, 'Winner') : null),
        h('td', { class: 'num' }, `${row.submissionScore}/10`),
        h('td', { class: 'num' }, row.penaltyPoints ? `−${row.penaltyPoints}` : '0'),
        h('td', { class: 'num' }, h('strong', null, row.finalScore))))))));
    return panel;
  }

  function submissionsPanel(ctx) {
    const { hackathon, roles, submissions } = ctx;
    const canScore = roles.includes('Judge') && hackathon.status === 'IN_EVALUATION';
    const canReport = roles.includes('Mentor') && hackathon.status === 'RUNNING';
    const scored = submissions.filter((item) => item.score !== null && item.score !== undefined).length;
    const panel = h('section', { class: 'panel', 'aria-labelledby': 'submissions-title' },
      h('div', { class: 'panel-head' }, h('h2', { id: 'submissions-title' }, 'Submissions'),
        h('p', null, submissions.length ? `${scored} of ${submissions.length} scored` : 'None yet')));
    if (!submissions.length) {
      panel.append(h('p', null, hackathon.status === 'RUNNING' ? 'Teams can submit until the event ends.' : 'No team submitted a project.'));
      return panel;
    }
    panel.append(h('ul', { class: 'item-list' }, submissions.map((submission) => {
      const item = h('li', { class: 'item' },
        h('div', { class: 'item-head' },
          h('strong', null, submission.teamName || `Team ${submission.participatingTeamId}`),
          h('span', { class: 'meta' }, `Submitted ${dayTime(submission.submittedAt)}`)),
        h('p', null, submission.response),
        h('a', { href: submission.responseURL, target: '_blank', rel: 'noopener noreferrer' }, submission.responseURL),
        submission.score !== null && submission.score !== undefined
          ? h('p', { class: 'status-line' }, `Scored ${submission.score}/10. ${submission.evaluationComment || ''}`)
          : null);
      if (canScore && (submission.score === null || submission.score === undefined)) item.append(scoreForm(ctx, submission));
      if (canReport) item.append(reportForm(ctx, submission));
      return item;
    })));
    return panel;
  }

  function scoreForm(ctx, submission) {
    const form = h('form', { class: 'inline-form' },
      h('div', { class: 'field-row' },
        h('label', null, 'Score (0 to 10)', h('input', { name: 'score', type: 'number', min: 0, max: 10, step: 1, required: true })),
        h('label', null, 'Comment for the team', h('input', { name: 'comment', required: true, maxlength: 2000 }))),
      h('div', { class: 'actions' }, h('button', { class: 'button primary small', type: 'submit' }, 'Save score')));
    form.addEventListener('submit', (event) => {
      event.preventDefault();
      const values = formValues(form);
      busy(form.querySelector('[type="submit"]'), async () => {
        await api(`/api/hackathons/${ctx.hackathon.id}/submissions/${submission.id}/evaluations`,
          { method: 'POST', body: { score: Number(values.score), comment: values.comment } });
        toast(`Score saved for ${submission.teamName}.`);
        reloadDetail(ctx);
      });
    });
    return form;
  }

  function reportForm(ctx, submission) {
    const form = h('form', { class: 'inline-form' },
      h('label', null, 'What is wrong?', h('input', { name: 'reason', required: true, maxlength: 500 })),
      h('label', null, 'Urgency', urgencySelect()),
      h('div', { class: 'actions' }, h('button', { class: 'button small', type: 'submit' }, 'Report to the organizer')));
    form.addEventListener('submit', (event) => {
      event.preventDefault();
      busy(form.querySelector('[type="submit"]'), async () => {
        await api(`/api/hackathons/${ctx.hackathon.id}/reports/participating-teams/${submission.participatingTeamId}`,
          { method: 'POST', body: formValues(form) });
        form.reset();
        toast('Report sent to the organizer.');
      });
    });
    return h('details', null, h('summary', { class: 'text-button' }, `Report ${submission.teamName}`), form);
  }

  function reportsPanel(ctx) {
    const { hackathon, reports } = ctx;
    const canResolve = hackathon.status === 'RUNNING' || hackathon.status === 'IN_EVALUATION';
    const open = reports.filter((report) => !report.resolved).length;
    const panel = h('section', { class: 'panel', 'aria-labelledby': 'reports-title' },
      h('div', { class: 'panel-head' }, h('h2', { id: 'reports-title' }, 'Mentor reports'),
        h('p', null, reports.length ? `${open} waiting for a decision` : 'No reports')));
    if (!reports.length) return panel;
    const outcome = { NO_ACTION: 'Closed with no action', POINT_DEDUCTION: 'Points deducted', TEAM_DISQUALIFICATION: 'Team disqualified' };
    panel.append(h('ul', { class: 'item-list' }, reports.map((report) => {
      const item = h('li', { class: 'item' },
        h('div', { class: 'item-head' },
          h('strong', null, report.teamName || `Team ${report.participatingTeamId}`),
          h('span', { class: 'meta' }, `${report.urgency.toLowerCase()} urgency, ${dayTime(report.createdAt)}`)),
        h('p', null, report.reason),
        report.resolved ? h('p', { class: 'status-line' }, report.resolution ? outcome[report.resolution] : 'Archived') : null);
      if (!report.resolved && canResolve) item.append(sanctionForm(ctx, report));
      return item;
    })));
    return panel;
  }

  function sanctionForm(ctx, report) {
    const points = h('input', { name: 'points', type: 'number', min: 1, max: 10, value: 1 });
    const pointsLabel = h('label', null, 'Points to deduct', points);
    const type = h('select', { name: 'sanctionType' },
      h('option', { value: 'POINT_DEDUCTION' }, 'Deduct points'),
      h('option', { value: 'TEAM_DISQUALIFICATION' }, 'Disqualify the team'),
      h('option', { value: 'NO_ACTION' }, 'No action needed'));
    type.addEventListener('change', () => { pointsLabel.hidden = type.value !== 'POINT_DEDUCTION'; });
    const form = h('form', { class: 'inline-form' },
      h('div', { class: 'field-row' }, h('label', null, 'Decision', type), pointsLabel),
      h('label', null, 'Reason shown in the record', h('input', { name: 'reason', required: true, maxlength: 500 })),
      h('div', { class: 'actions' },
        h('button', { class: 'button primary small', type: 'submit' }, 'Apply decision'),
        h('button', { class: 'button small', type: 'button', onclick: (event) => busy(event.currentTarget, async () => {
          await api(`/api/hackathons/${ctx.hackathon.id}/reports/${report.id}/archive`, { method: 'POST' });
          toast('Report archived.');
          reloadDetail(ctx);
        }) }, 'Archive')));
    form.addEventListener('submit', (event) => {
      event.preventDefault();
      const values = formValues(form);
      const body = { sanctionType: values.sanctionType, reason: values.reason };
      if (values.sanctionType === 'POINT_DEDUCTION') body.points = Number(values.points);
      busy(form.querySelector('[type="submit"]'), async () => {
        await api(`/api/hackathons/${ctx.hackathon.id}/reports/${report.id}/sanction`, { method: 'POST', body });
        toast('Decision applied.');
        reloadDetail(ctx);
      });
    });
    return form;
  }

  function supportPanel(ctx) {
    const { hackathon, supportRequests } = ctx;
    const open = supportRequests.filter((request) => request.status === 'OPEN').length;
    const panel = h('section', { class: 'panel', 'aria-labelledby': 'support-title' },
      h('div', { class: 'panel-head' }, h('h2', { id: 'support-title' }, 'Support requests'),
        h('p', null, supportRequests.length ? `${open} open` : 'No requests')));
    if (!supportRequests.length) return panel;
    panel.append(h('ul', { class: 'item-list' }, supportRequests.map((request) => {
      const item = h('li', { class: 'item' },
        h('div', { class: 'item-head' },
          h('strong', null, `${request.title}`),
          h('span', { class: 'meta' }, `${request.teamName || 'Team'}, ${request.urgency.toLowerCase()} urgency, ${dayTime(request.createdAt)}`)),
        h('p', null, request.description),
        request.replyMessage ? h('p', { class: 'status-line' }, `Answered: ${request.replyMessage}`) : null,
        request.callStartsAt ? h('p', { class: 'status-line' }, `Call booked for ${dayTime(request.callStartsAt)}. `,
          request.callMeetingURL ? h('a', { href: request.callMeetingURL, target: '_blank', rel: 'noopener noreferrer' }, 'Meeting link') : null) : null);
      if (request.status === 'OPEN' && hackathon.status === 'RUNNING') item.append(replyForms(ctx, request));
      return item;
    })));
    return panel;
  }

  function replyForms(ctx, request) {
    const base = `/api/hackathons/${ctx.hackathon.id}/support-requests/${request.id}`;
    const reply = h('form', { class: 'inline-form' },
      h('label', null, 'Reply', h('textarea', { name: 'message', required: true, maxlength: 2000 })),
      h('div', { class: 'actions' }, h('button', { class: 'button primary small', type: 'submit' }, 'Send reply')));
    reply.addEventListener('submit', (event) => {
      event.preventDefault();
      busy(reply.querySelector('[type="submit"]'), async () => {
        await api(`${base}/reply`, { method: 'POST', body: formValues(reply) });
        toast('Reply sent.');
        reloadDetail(ctx);
      });
    });
    const call = h('form', { class: 'inline-form' },
      h('div', { class: 'field-row' },
        h('label', null, 'Starts', h('input', { name: 'startsAt', type: 'datetime-local', required: true })),
        h('label', null, 'Length', h('select', { name: 'minutes' },
          [15, 30, 45, 60].map((minutes) => h('option', { value: minutes, selected: minutes === 30 }, `${minutes} minutes`))))),
      h('label', null, 'Title', h('input', { name: 'title', required: true, maxlength: 150, value: `Help with: ${request.title}`.slice(0, 150) })),
      h('label', null, 'Agenda', h('input', { name: 'description', required: true, maxlength: 2000 })),
      h('div', { class: 'actions' }, h('button', { class: 'button small', type: 'submit' }, 'Book the call')));
    call.addEventListener('submit', (event) => {
      event.preventDefault();
      const values = formValues(call);
      busy(call.querySelector('[type="submit"]'), async () => {
        await api(`${base}/calls`, { method: 'POST', body: {
          startsAt: values.startsAt, duration: `PT${values.minutes}M`, title: values.title, description: values.description } });
        toast('Call booked. The team receives the invitation.');
        reloadDetail(ctx);
      });
    });
    return h('div', null, reply, h('details', null, h('summary', { class: 'text-button' }, 'Book a video call instead'), call));
  }

  // ---------------------------------------------------------------------------------------------- workspace

  async function renderWorkspace() {
    if (!state.account) {
      main.replaceChildren(
        h('section', { class: 'page-head' }, h('div', { class: 'wrap' },
          h('h1', null, 'Your workspace'),
          h('p', null, 'Your team, your invitations and the events you run live here.'))),
        h('div', { class: 'wrap section' }, h('div', { class: 'empty' },
          h('h3', null, 'Sign in to open your workspace'),
          h('div', { class: 'actions' },
            h('button', { class: 'button primary', type: 'button', onclick: () => openAuth('signin') }, 'Sign in'),
            h('button', { class: 'button', type: 'button', onclick: () => openAuth('register') }, 'Create an account')))));
      return;
    }
    const account = state.account;
    const head = h('section', { class: 'page-head' }, h('div', { class: 'wrap' },
      h('h1', null, `Hi ${account.name || account.username}`),
      h('p', null, account.role === 'STAFF'
        ? 'The events you organize, judge or mentor, and a form to create a new one.'
        : 'Your team, your invitations and the hackathons you can still join.')));
    const grid = h('div', { class: 'wrap workspace' }, h('div', { class: 'skeleton-row wide' }));
    main.replaceChildren(head, grid);
    try {
      grid.replaceChildren(...(account.role === 'STAFF' ? await staffWorkspace(account) : await participantWorkspace(account)));
    } catch (error) {
      grid.replaceChildren(h('div', { class: 'empty wide' }, h('h3', null, 'Your workspace could not be loaded'), h('p', null, error.message)));
    }
  }

  async function allHackathons() {
    const page = await api('/api/hackathons/search?size=100&sort=id,desc');
    return page.content || [];
  }

  async function participantWorkspace(account) {
    const [team, invitations, hackathons] = await Promise.all([
      apiOrNull('/api/teams/mine'), api('/api/invitations'), allHackathons()]);
    const openEvents = hackathons.filter(registrationOpenNow);
    return [
      teamPanel(account, team),
      invitationsPanel(invitations, team),
      h('section', { class: 'panel wide', 'aria-labelledby': 'open-title' },
        h('div', { class: 'panel-head' }, h('h2', { id: 'open-title' }, 'Open for registration'),
          h('p', null, team && team.leaderId === account.id ? 'Open an event to register your team.' : 'Your team leader registers the team.')),
        openEvents.length
          ? h('ul', { class: 'event-list' }, openEvents.map((event) => eventRow(event)))
          : h('p', null, 'No hackathon is taking registrations right now.'))
    ];
  }

  function teamPanel(account, team) {
    const panel = h('section', { class: 'panel', 'aria-labelledby': 'team-title' });
    if (!team) {
      const form = h('form', { class: 'stack-form' },
        h('label', null, 'Team name', h('input', { name: 'name', required: true, maxlength: 100 })),
        h('button', { class: 'button primary', type: 'submit' }, 'Create team'));
      form.addEventListener('submit', (event) => {
        event.preventDefault();
        busy(form.querySelector('[type="submit"]'), async () => {
          const created = await api('/api/teams', { method: 'POST', body: formValues(form) });
          toast(`${created.name} is created. Invite your teammates next.`);
          renderWorkspace();
        });
      });
      panel.append(h('h2', { id: 'team-title' }, 'Your team'),
        h('p', null, 'You are not in a team yet. Create one and become its leader, or accept an invitation.'), form);
      return panel;
    }
    const isLeader = team.leaderId === account.id;
    panel.append(
      h('div', { class: 'panel-head' }, h('h2', { id: 'team-title' }, team.name), h('p', null, `${team.members.length} ${team.members.length === 1 ? 'member' : 'members'}`)),
      h('ul', { class: 'member-list' }, team.members.map((member) => h('li', null,
        h('span', { class: 'avatar', 'aria-hidden': 'true' }, initials(member)),
        h('span', null, h('strong', null, fullName(member)), h('br'), h('span', { class: 'meta' }, `@${member.username}`)),
        member.id === team.leaderId ? h('span', { class: 'chip neutral' }, 'Leader') : null))));
    if (isLeader) {
      const form = h('form', { class: 'inline-form' },
        h('label', null, 'Invite someone by username', h('input', { name: 'username', required: true, autocomplete: 'off' })),
        h('div', { class: 'actions' }, h('button', { class: 'button primary small', type: 'submit' }, 'Send invitation')));
      form.addEventListener('submit', (event) => {
        event.preventDefault();
        busy(form.querySelector('[type="submit"]'), async () => {
          const person = await api(`/api/users/search?username=${encodeURIComponent(formValues(form).username)}`);
          await api(`/api/invitations/invite/${person.id}`, { method: 'POST' });
          form.reset();
          toast(`Invitation sent to ${fullName(person)}.`);
        });
      });
      panel.append(form);
    }
    return panel;
  }

  function invitationsPanel(invitations, team) {
    const pending = invitations.filter((invitation) => invitation.status === 'PENDING');
    const panel = h('section', { class: 'panel', 'aria-labelledby': 'invitations-title' },
      h('div', { class: 'panel-head' }, h('h2', { id: 'invitations-title' }, 'Invitations'),
        h('p', null, pending.length ? `${pending.length} waiting for you` : 'Nothing waiting')));
    if (!invitations.length) {
      panel.append(h('p', null, 'When a team leader invites you, the invitation appears here.'));
      return panel;
    }
    const statusText = { PENDING: 'Waiting for your answer', ACCEPTED: 'Accepted', REJECTED: 'Declined' };
    panel.append(h('ul', { class: 'item-list' }, invitations.map((invitation) => {
      const answer = (verb, done) => {
        const button = h('button', { class: `button small ${verb === 'accept' ? 'primary' : ''}`, type: 'button' }, verb === 'accept' ? 'Join team' : 'Decline');
        button.addEventListener('click', () => busy(button, async () => {
          await api(`/api/invitations/${invitation.id}/${verb}`, { method: 'POST' });
          toast(done);
          renderWorkspace();
        }));
        return button;
      };
      return h('li', { class: 'item' },
        h('div', { class: 'item-head' }, h('strong', null, invitation.teamName || `Team ${invitation.teamId}`), h('span', { class: 'meta' }, statusText[invitation.status])),
        invitation.status === 'PENDING'
          ? (team ? h('p', { class: 'meta' }, 'Leave your current team before joining another one.')
            : h('div', { class: 'actions' }, answer('accept', `You joined ${invitation.teamName}.`), answer('reject', 'Invitation declined.')))
          : null);
    })));
    return panel;
  }

  async function staffWorkspace(account) {
    const hackathons = await allHackathons();
    const mine = hackathons
      .map((event) => ({ event, roles: [
        event.organizer === account.id ? 'Organizer' : null,
        event.judge === account.id ? 'Judge' : null,
        (event.mentors || []).includes(account.id) ? 'Mentor' : null].filter(Boolean) }))
      .filter((entry) => entry.roles.length);
    return [
      h('section', { class: 'panel wide', 'aria-labelledby': 'mine-title' },
        h('div', { class: 'panel-head' }, h('h2', { id: 'mine-title' }, 'Your events'),
          h('p', null, mine.length ? `${mine.length} ${mine.length === 1 ? 'event' : 'events'}` : 'None yet')),
        mine.length
          ? h('ul', { class: 'event-list' }, mine.map(({ event, roles }) =>
            eventRow(event, h('div', { class: 'role-tags', style: 'margin-top:.5rem' }, roles.map((role) => h('span', { class: 'chip neutral' }, role))))))
          : h('p', null, 'Create a hackathon below, or ask an organizer to add you as judge or mentor.')),
      createHackathonPanel()
    ];
  }

  function createHackathonPanel() {
    const localInput = (offsetDays, hour) => {
      const date = new Date();
      date.setDate(date.getDate() + offsetDays);
      date.setHours(hour, 0, 0, 0);
      const pad = (n) => String(n).padStart(2, '0');
      return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:00`;
    };
    const onlineBox = h('input', { type: 'checkbox', name: 'online' });
    const venueField = h('label', null, 'Venue', h('input', { name: 'location', maxlength: 200, placeholder: 'City, building' }));
    onlineBox.addEventListener('change', () => { venueField.hidden = onlineBox.checked; });

    const form = h('form', { class: 'stack-form' },
      h('fieldset', null, h('legend', null, 'The challenge'),
        h('div', { class: 'field-row' },
          h('label', null, 'Name', h('input', { name: 'name', required: true, maxlength: 160 })),
          h('label', null, 'Theme', h('input', { name: 'type', required: true, maxlength: 100, placeholder: 'Sustainability, fintech…' }))),
        h('label', null, 'Rules and brief', h('textarea', { name: 'regulation', required: true, maxlength: 2000 })),
        h('label', null, 'What teams deliver', h('input', { name: 'delivery', required: true, maxlength: 100, value: 'Public Git repository and a short demo video' }))),
      h('fieldset', null, h('legend', null, 'Format and prize'),
        h('label', { class: 'check' }, onlineBox, 'Online event'),
        venueField,
        h('div', { class: 'field-row' },
          h('label', null, 'Prize in euros', h('input', { name: 'prize', type: 'number', min: 0, step: '0.01', required: true, value: '1000' })),
          h('label', null, 'Maximum team size', h('input', { name: 'maxTeamSize', type: 'number', min: 1, max: 20, required: true, value: '4' })),
          h('label', null, 'How the winner is chosen', h('select', { name: 'rankingPolicy' },
            Object.entries(RANKING_RULES).map(([value, text]) => h('option', { value }, text.replace('Highest score wins. ', ''))))))),
      h('fieldset', null, h('legend', null, 'Dates'),
        h('div', { class: 'field-row' },
          h('label', null, 'Registration opens', h('input', { name: 'regStart', type: 'datetime-local', required: true, value: localInput(0, 9) })),
          h('label', null, 'Registration closes', h('input', { name: 'regEnd', type: 'datetime-local', required: true, value: localInput(14, 18) }))),
        h('div', { class: 'field-row' },
          h('label', null, 'Event starts', h('input', { name: 'eventStart', type: 'datetime-local', required: true, value: localInput(21, 9) })),
          h('label', null, 'Event ends', h('input', { name: 'eventEnd', type: 'datetime-local', required: true, value: localInput(23, 18) })))),
      h('fieldset', null, h('legend', null, 'Staff'),
        h('label', null, 'Judge’s email', h('input', { name: 'judgeEmail', type: 'email', required: true })),
        h('label', null, 'Mentors’ emails', h('input', { name: 'mentorEmails', placeholder: 'Separate several emails with commas' }),
          h('span', { class: 'hint' }, 'Judges and mentors need a staff account first.'))),
      h('div', { class: 'actions' }, h('button', { class: 'button primary', type: 'submit' }, 'Create hackathon')));

    form.addEventListener('submit', (event) => {
      event.preventDefault();
      const values = formValues(form);
      const body = {
        name: values.name, type: values.type, regulation: values.regulation, delivery: values.delivery,
        online: onlineBox.checked, location: onlineBox.checked ? null : (values.location || null),
        prize: Number(values.prize), maxTeamSize: Number(values.maxTeamSize), rankingPolicy: values.rankingPolicy,
        subscriptionDates: { startAt: values.regStart, endAt: values.regEnd },
        dates: { startAt: values.eventStart, endAt: values.eventEnd },
        judgeEmail: values.judgeEmail,
        mentorEmails: (values.mentorEmails || '').split(',').map((email) => email.trim()).filter(Boolean)
      };
      busy(form.querySelector('[type="submit"]'), async () => {
        const created = await api('/api/hackathons', { method: 'POST', body });
        toast(`${created.name} is created and open for registration.`);
        window.location.hash = `#/hackathons/${created.id}`;
      });
    });
    return h('section', { class: 'panel wide', 'aria-labelledby': 'create-title' },
      h('div', { class: 'panel-head' }, h('h2', { id: 'create-title' }, 'Create a hackathon'),
        h('p', null, 'It opens for registration right away; you stay its organizer.')),
      form);
  }

  // ---------------------------------------------------------------------------------------------- routing

  function route() {
    const hash = window.location.hash || '#/';
    const detail = hash.match(/^#\/hackathons\/(\d+)$/);
    const view = detail ? 'detail' : hash === '#/workspace' ? 'workspace' : 'explore';
    document.querySelectorAll('[data-nav]').forEach((link) => {
      const current = (view === 'workspace' && link.dataset.nav === 'workspace') || (view !== 'workspace' && link.dataset.nav === 'explore');
      if (current) link.setAttribute('aria-current', 'page'); else link.removeAttribute('aria-current');
    });
    if (hash === '#hackathons') return;
    window.scrollTo(0, 0);
    if (detail) renderDetail(detail[1]);
    else if (view === 'workspace') renderWorkspace();
    else renderExplore();
  }

  $('#tab-signin').addEventListener('click', () => setAuthTab('signin'));
  $('#tab-register').addEventListener('click', () => setAuthTab('register'));
  $('#signin-form').addEventListener('submit', (event) => submitAuth(event, '/api/auth/login', 'You are signed in.'));
  $('#register-form').addEventListener('submit', (event) => submitAuth(event, '/api/auth/register', 'Your account is ready. Create or join a team next.'));
  window.addEventListener('hashchange', route);

  refreshProfile().then(route);
})();

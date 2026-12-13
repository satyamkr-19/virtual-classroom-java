(function () {
    // 1. Sidebar Drawer Toggle
    window.toggleSidebar = function (forceOpen) {
        const sb = document.getElementById('vcSidebar');
        const bd = document.getElementById('vcSidebarBackdrop');
        const btn = document.getElementById('vcMenuToggleBtn');
        if (!sb) return;
        const open = typeof forceOpen === 'boolean' ? forceOpen : !sb.classList.contains('is-open');
        sb.classList.toggle('is-open', open);
        if (bd) bd.classList.toggle('show', open);
        if (btn) btn.setAttribute('aria-expanded', open ? 'true' : 'false');
    };

    // 2. Workspace Switcher Popover
    const wsBtn = document.getElementById('vcWorkspaceBtn');
    const wsMenu = document.getElementById('vcWorkspaceMenu');
    if (wsBtn && wsMenu) {
        wsBtn.addEventListener('click', (e) => {
            e.stopPropagation();
            wsMenu.classList.toggle('d-none');
        });
        document.addEventListener('click', (e) => {
            if (!wsMenu.classList.contains('d-none') && !wsMenu.contains(e.target) && !wsBtn.contains(e.target)) {
                wsMenu.classList.add('d-none');
            }
        });
    }

    // 3. Accordion Submenus (matching grid-rows-[1fr] / [0fr] transition)
    document.querySelectorAll('.vc-acc-trigger').forEach(trigger => {
        trigger.addEventListener('click', () => {
            const group = trigger.closest('.vc-acc-group');
            if (!group) return;
            group.classList.toggle('is-open');
        });
    });

    // 4. Command Search Palette (Ctrl+K / Cmd+K)
    const searchModal = document.getElementById('vcSearchModal');
    const searchInput = document.getElementById('vcSearchInput');
    const searchResults = document.getElementById('vcSearchResults');

    function getNavLinks() {
        const links = [];
        document.querySelectorAll('#vcSidebar a.vc-nav-item[href]').forEach(a => {
            const titleEl = a.querySelector('.vc-nav-title');
            const title = titleEl ? titleEl.textContent.trim() : a.textContent.trim();
            links.push({ title, href: a.getAttribute('href') });
        });
        return links;
    }

    function renderSearchResults(query) {
        if (!searchResults) return;
        const q = (query || '').trim().toLowerCase();
        const items = getNavLinks().filter(item => !q || item.title.toLowerCase().includes(q));
        searchResults.innerHTML = '';

        if (items.length === 0) {
            const empty = document.createElement('div');
            empty.className = 'text-center text-muted small py-4';
            empty.textContent = 'No matching pages or actions found.';
            searchResults.appendChild(empty);
            return;
        }

        items.slice(0, 8).forEach((item, idx) => {
            const a = document.createElement('a');
            a.href = item.href;
            a.className = 'vc-search-result-item' + (idx === 0 ? ' is-highlighted' : '');
            const icon = document.createElement('i');
            icon.className = 'bi bi-hash text-muted';
            const span = document.createElement('span');
            span.textContent = item.title;
            a.appendChild(icon);
            a.appendChild(span);
            searchResults.appendChild(a);
        });
    }

    window.openSearchModal = function () {
        if (!searchModal) return;
        window.toggleSidebar(false);
        searchModal.classList.remove('d-none');
        renderSearchResults('');
        if (searchInput) {
            searchInput.value = '';
            setTimeout(() => searchInput.focus(), 20);
        }
    };

    window.closeSearchModal = function () {
        if (searchModal) searchModal.classList.add('d-none');
    };

    if (searchInput) {
        searchInput.addEventListener('input', () => renderSearchResults(searchInput.value));
        searchInput.addEventListener('keydown', (e) => {
            if (e.key === 'Enter') {
                const first = searchResults ? searchResults.querySelector('a.vc-search-result-item') : null;
                if (first) {
                    e.preventDefault();
                    window.location.href = first.getAttribute('href');
                }
            }
        });
    }

    document.addEventListener('keydown', (e) => {
        if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'k') {
            e.preventDefault();
            if (searchModal && searchModal.classList.contains('d-none')) {
                window.openSearchModal();
            } else {
                window.closeSearchModal();
            }
        } else if (e.key === 'Escape') {
            window.closeSearchModal();
            window.toggleSidebar(false);
        }
    });
})();

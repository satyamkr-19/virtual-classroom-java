(function () {
    function getCoverDiameter(width, height, x, y) {
        return Math.ceil(
            2 * Math.max(
                Math.hypot(x, y),
                Math.hypot(width - x, y),
                Math.hypot(x, height - y),
                Math.hypot(width - x, height - y)
            )
        );
    }

    function enhanceButton(btn) {
        if (!btn || btn.dataset.originInit === 'true') return;
        if (btn.classList.contains('btn-link') || btn.classList.contains('btn-close')) return;

        btn.dataset.originInit = 'true';
        btn.classList.add('vc-origin-btn');

        // Wrap existing children inside .vc-origin-label so text stays above the radial fill
        const label = document.createElement('span');
        label.className = 'vc-origin-label';

        const floatingBadges = [];
        while (btn.firstChild) {
            const child = btn.firstChild;
            if (child.nodeType === Node.ELEMENT_NODE && child.classList.contains('translate-middle')) {
                floatingBadges.push(child);
                btn.removeChild(child);
            } else {
                label.appendChild(child);
            }
        }

        const clip = document.createElement('span');
        clip.className = 'vc-origin-clip';
        clip.setAttribute('aria-hidden', 'true');

        const fill = document.createElement('span');
        fill.className = 'vc-origin-fill';
        clip.appendChild(fill);

        btn.appendChild(clip);
        btn.appendChild(label);
        floatingBadges.forEach(b => btn.appendChild(b));

        let originX = 0;
        let originY = 0;
        let hovered = false;
        let pressed = false;

        function isDisabled() {
            return btn.disabled || btn.getAttribute('aria-disabled') === 'true';
        }

        function setOrigin(x, y) {
            const rect = btn.getBoundingClientRect();
            originX = x;
            originY = y;
            const diameter = getCoverDiameter(rect.width, rect.height, x, y);
            fill.style.left = x + 'px';
            fill.style.top = y + 'px';
            fill.style.width = diameter + 'px';
            fill.style.height = diameter + 'px';
        }

        function setFromPointer(e) {
            const rect = btn.getBoundingClientRect();
            setOrigin(e.clientX - rect.left, e.clientY - rect.top);
        }

        function setFromCenter() {
            const rect = btn.getBoundingClientRect();
            setOrigin(rect.width / 2, rect.height / 2);
        }

        function syncState() {
            const active = !isDisabled() && (hovered || pressed);
            btn.setAttribute('data-origin-active', active ? 'true' : 'false');
            btn.setAttribute('data-pressed', pressed && !isDisabled() ? 'true' : 'false');
        }

        btn.addEventListener('pointerenter', (e) => {
            if (isDisabled()) return;
            setFromPointer(e);
            hovered = true;
            syncState();
        });

        btn.addEventListener('pointerdown', (e) => {
            if (isDisabled() || e.button !== 0) return;
            setFromPointer(e);
            pressed = true;
            hovered = true;
            syncState();
        });

        btn.addEventListener('pointerup', () => {
            pressed = false;
            syncState();
        });

        btn.addEventListener('pointerleave', () => {
            hovered = false;
            pressed = false;
            syncState();
        });

        btn.addEventListener('pointercancel', () => {
            pressed = false;
            syncState();
        });

        btn.addEventListener('focus', () => {
            if (isDisabled()) return;
            if (btn.matches(':focus-visible')) {
                setFromCenter();
                hovered = true;
                syncState();
            }
        });

        btn.addEventListener('blur', () => {
            hovered = false;
            pressed = false;
            syncState();
        });

        btn.addEventListener('keydown', (e) => {
            if (isDisabled() || e.repeat || (e.key !== ' ' && e.key !== 'Enter')) return;
            setFromCenter();
            pressed = true;
            hovered = true;
            syncState();
        });

        btn.addEventListener('keyup', (e) => {
            if (e.key === ' ' || e.key === 'Enter') {
                pressed = false;
                if (!btn.matches(':focus-visible')) {
                    hovered = false;
                }
                syncState();
            }
        });

        if (typeof ResizeObserver !== 'undefined') {
            const ro = new ResizeObserver(() => {
                if (hovered || pressed) {
                    const rect = btn.getBoundingClientRect();
                    const d = getCoverDiameter(rect.width, rect.height, originX, originY);
                    fill.style.width = d + 'px';
                    fill.style.height = d + 'px';
                }
            });
            ro.observe(btn);
        }
    }

    function initAll() {
        document.querySelectorAll('.btn').forEach(enhanceButton);
    }

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', initAll);
    } else {
        initAll();
    }

    if (typeof MutationObserver !== 'undefined') {
        const mo = new MutationObserver((mutations) => {
            for (const m of mutations) {
                m.addedNodes.forEach((node) => {
                    if (node.nodeType !== Node.ELEMENT_NODE) return;
                    if (node.classList && node.classList.contains('btn')) enhanceButton(node);
                    if (node.querySelectorAll) node.querySelectorAll('.btn').forEach(enhanceButton);
                });
            }
        });
        mo.observe(document.documentElement, { childList: true, subtree: true });
    }
})();

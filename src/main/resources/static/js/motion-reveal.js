(function () {
    const prefersReduced = window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches;
    if (prefersReduced || !('IntersectionObserver' in window)) {
        return;
    }

    const targets = Array.from(document.querySelectorAll('.vc-reveal, .vc-card, .vc-stat-card'));
    if (targets.length === 0) return;

    const foldThreshold = window.innerHeight * 0.96;
    const belowFold = [];

    targets.forEach((el) => {
        const rect = el.getBoundingClientRect();
        if (rect.top > foldThreshold) {
            el.classList.add('vc-reveal-pending');
            belowFold.push(el);
        }
    });

    if (belowFold.length === 0) return;

    let revealIndex = 0;
    const observer = new IntersectionObserver(
        (entries, obs) => {
            entries.forEach((entry) => {
                if (!entry.isIntersecting) return;
                const el = entry.target;
                const delay = Math.min(revealIndex * 55, 220);
                revealIndex++;
                el.style.transitionDelay = delay + 'ms';
                el.classList.remove('vc-reveal-pending');
                el.classList.add('vc-reveal-visible');
                obs.unobserve(el);
                setTimeout(() => {
                    el.style.transitionDelay = '';
                }, delay + 500);
            });
        },
        { threshold: 0.08, rootMargin: '0px 0px -24px 0px' }
    );

    belowFold.forEach((el) => observer.observe(el));
})();

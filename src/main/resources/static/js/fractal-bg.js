(function () {
    if (document.getElementById('vcFractalBg')) return;

    const CONFIG = {
        dotSize: 4.5,
        dotSpacing: 20,
        dotOpacityLight: 0.22,
        dotOpacityDark: 0.14,
        waveIntensity: 26,
        waveRadius: 210,
        dotColorLight: 'rgba(92, 88, 80, 1)',
        glowColorLight: 'rgba(79, 70, 229, 1)',
        dotColorDark: 'rgba(228, 228, 231, 1)',
        glowColorDark: 'rgba(244, 244, 245, 1)',
        noiseOpacityLight: 0.025,
        noiseOpacityDark: 0.015
    };

    const root = document.createElement('div');
    root.id = 'vcFractalBg';
    root.className = 'vc-fractal-bg';
    root.setAttribute('aria-hidden', 'true');

    const canvas = document.createElement('canvas');
    canvas.id = 'vcFractalCanvas';
    canvas.className = 'vc-fractal-canvas';
    root.appendChild(canvas);

    const glowOuter = document.createElement('div');
    glowOuter.className = 'vc-fractal-glow-outer';
    const glowInner = document.createElement('div');
    glowInner.className = 'vc-fractal-glow-inner';
    root.appendChild(glowOuter);
    root.appendChild(glowInner);

    const noiseWrap = document.createElement('div');
    noiseWrap.className = 'vc-fractal-noise';
    noiseWrap.style.opacity = String(CONFIG.noiseOpacityLight);
    noiseWrap.innerHTML =
        '<svg xmlns="http://www.w3.org/2000/svg" width="100%" height="100%">' +
        '<filter id="vcFractalNoiseFilter">' +
        '<feTurbulence type="fractalNoise" baseFrequency="0.65" numOctaves="3" stitchTiles="stitch"/>' +
        '</filter>' +
        '<rect width="100%" height="100%" filter="url(#vcFractalNoiseFilter)"/>' +
        '</svg>';
    root.appendChild(noiseWrap);

    document.body.prepend(root);

    requestAnimationFrame(() => {
        root.classList.add('is-visible');
    });

    const ctx = canvas.getContext('2d');
    if (!ctx) return;

    let mousePos = { x: 0.62, y: 0.42 };
    let hasPointerMoved = false;
    let skip = 1;
    let lowFpsStreak = 0;
    let frameCount = 0;
    let lastFpsCheck = performance.now();
    let lastDrawTime = 0;
    let animId = null;

    function getThemeColors() {
        const isDark = document.documentElement.getAttribute('data-bs-theme') === 'dark';
        return {
            isDark,
            dotOpacity: isDark ? CONFIG.dotOpacityDark : CONFIG.dotOpacityLight,
            dotColor: isDark ? CONFIG.dotColorDark : CONFIG.dotColorLight,
            glowColor: isDark ? CONFIG.glowColorDark : CONFIG.glowColorLight
        };
    }

    function getResponsiveMetrics() {
        const w = window.innerWidth;
        if (w < 768) {
            return { dotSize: CONFIG.dotSize * 0.8, dotSpacing: CONFIG.dotSpacing * 1.4 };
        }
        if (w < 1024) {
            return { dotSize: CONFIG.dotSize * 0.9, dotSpacing: CONFIG.dotSpacing * 1.2 };
        }
        return { dotSize: CONFIG.dotSize, dotSpacing: CONFIG.dotSpacing };
    }

    function updateGlowStyles() {
        const { glowColor, isDark } = getThemeColors();
        canvas.style.mixBlendMode = isDark ? 'normal' : 'multiply';
        noiseWrap.style.opacity = String(isDark ? CONFIG.noiseOpacityDark : CONFIG.noiseOpacityLight);

        const outerAlpha = isDark ? '0.05)' : '0.07)';
        const innerAlpha = isDark ? '0.09)' : '0.12)';

        glowOuter.style.background =
            `radial-gradient(circle, ${glowColor.replace('1)', outerAlpha)} 0%, ${glowColor.replace('1)', '0)')} 70%)`;
        glowOuter.style.left = `${mousePos.x * 100}%`;
        glowOuter.style.top = `${mousePos.y * 100}%`;

        glowInner.style.background =
            `radial-gradient(circle, ${glowColor.replace('1)', innerAlpha)} 0%, ${glowColor.replace('1)', '0)')} 70%)`;
        glowInner.style.left = `${mousePos.x * 100}%`;
        glowInner.style.top = `${mousePos.y * 100}%`;
    }

    function resizeCanvas() {
        const dpr = Math.min(window.devicePixelRatio || 1, 2);
        const w = window.innerWidth;
        const h = window.innerHeight;
        canvas.width = Math.floor(w * dpr);
        canvas.height = Math.floor(h * dpr);
        ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    }

    function drawDots(time) {
        const width = window.innerWidth;
        const height = window.innerHeight;
        ctx.clearRect(0, 0, width, height);

        // Gentle ambient drift until user moves the pointer so wave motion is immediately visible
        if (!hasPointerMoved) {
            mousePos = {
                x: 0.62 + Math.sin(time * 0.0005) * 0.14,
                y: 0.42 + Math.cos(time * 0.0004) * 0.12
            };
            updateGlowStyles();
        }

        const { dotSize, dotSpacing } = getResponsiveMetrics();
        const { dotOpacity, dotColor, glowColor } = getThemeColors();

        const cols = Math.ceil(width / dotSpacing);
        const rows = Math.ceil(height / dotSpacing);
        const centerX = mousePos.x * width;
        const centerY = mousePos.y * height;

        for (let i = 0; i < cols; i += skip) {
            for (let j = 0; j < rows; j += skip) {
                const x = i * dotSpacing;
                const y = j * dotSpacing;

                const dx = x - centerX;
                const dy = y - centerY;
                const distance = Math.sqrt(dx * dx + dy * dy);

                let dotX = x;
                let dotY = y;

                if (distance < CONFIG.waveRadius) {
                    const waveStrength = Math.pow(1 - distance / CONFIG.waveRadius, 2);
                    const angle = Math.atan2(dy, dx);
                    const waveOffset =
                        Math.sin(distance * 0.05 - time * 0.005) *
                        CONFIG.waveIntensity *
                        waveStrength;
                    dotX += Math.cos(angle) * waveOffset;
                    dotY += Math.sin(angle) * waveOffset;

                    const glowRadius = dotSize * (1 + waveStrength);
                    const gradient = ctx.createRadialGradient(dotX, dotY, 0, dotX, dotY, glowRadius);
                    gradient.addColorStop(0, glowColor.replace('1)', `${Math.min(1, dotOpacity * (1 + waveStrength))})`));
                    gradient.addColorStop(1, glowColor.replace('1)', '0)'));
                    ctx.fillStyle = gradient;
                } else {
                    ctx.fillStyle = dotColor.replace('1)', `${dotOpacity})`);
                }

                ctx.beginPath();
                ctx.arc(dotX, dotY, dotSize / 2, 0, Math.PI * 2);
                ctx.fill();
            }
        }
    }

    function animate(time) {
        frameCount++;
        if (time - lastFpsCheck > 1500) {
            const fps = Math.round((frameCount * 1000) / (time - lastFpsCheck));
            frameCount = 0;
            lastFpsCheck = time;
            if (fps < 22) {
                lowFpsStreak++;
                if (lowFpsStreak >= 2) skip = 2;
            } else {
                lowFpsStreak = 0;
                skip = 1;
            }
        }

        if (time - lastDrawTime > 16) {
            drawDots(time);
            lastDrawTime = time;
        }
        animId = requestAnimationFrame(animate);
    }

    window.addEventListener('resize', resizeCanvas);
    window.addEventListener('mousemove', (e) => {
        hasPointerMoved = true;
        const w = window.innerWidth || 1;
        const h = window.innerHeight || 1;
        mousePos = { x: e.clientX / w, y: e.clientY / h };
        updateGlowStyles();
    });

    const themeObserver = new MutationObserver(() => updateGlowStyles());
    themeObserver.observe(document.documentElement, { attributes: true, attributeFilter: ['data-bs-theme'] });

    resizeCanvas();
    updateGlowStyles();

    const prefersReduced = window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches;
    if (prefersReduced) {
        drawDots(0);
    } else {
        animId = requestAnimationFrame(animate);
    }

    window.addEventListener('beforeunload', () => {
        if (animId) cancelAnimationFrame(animId);
        themeObserver.disconnect();
    });
})();

(function () {
    const panel = document.getElementById('vcChatbotPanel');
    const toggleBtn = document.getElementById('vcChatbotToggle');
    const closeBtn = document.getElementById('vcChatbotClose');
    const clearBtn = document.getElementById('vcChatbotClear');
    const messagesBox = document.getElementById('vcChatbotMessages');
    const form = document.getElementById('vcChatbotForm');
    const input = document.getElementById('vcChatbotInput');
    const modeBadge = document.getElementById('vcChatbotMode');

    if (!panel || !toggleBtn || !messagesBox || !form) return;

    let loaded = false;
    let busy = false;

    function getCsrfHeaders() {
        const tokenMeta = document.querySelector('meta[name="_csrf"]');
        const headerMeta = document.querySelector('meta[name="_csrf_header"]');
        const headers = { 'Content-Type': 'application/json' };
        if (tokenMeta && headerMeta && tokenMeta.content && headerMeta.content) {
            headers[headerMeta.content] = tokenMeta.content;
        }
        return headers;
    }

    function appendBubble(senderType, text, time) {
        const row = document.createElement('div');
        row.className = 'vc-chatbot-bubble ' + (senderType === 'USER' ? 'user' : 'bot');

        const body = document.createElement('div');
        body.style.whiteSpace = 'pre-wrap';
        body.textContent = text;
        row.appendChild(body);

        if (time) {
            const meta = document.createElement('div');
            meta.className = 'vc-chatbot-time';
            meta.textContent = time;
            row.appendChild(meta);
        }

        messagesBox.appendChild(row);
        messagesBox.scrollTop = messagesBox.scrollHeight;
        return row;
    }

    function showWelcomeIfEmpty() {
        if (messagesBox.children.length === 0) {
            appendBubble('BOT', 'Hi! Ask me about upcoming deadlines, live classes, your XP/progress, or any subject doubt.', '');
        }
    }

    function formatModeLabel(mode) {
        if (mode === 'LOCAL') return 'Course AI';
        if (mode === 'LIVE_WEB') return 'Live Web AI';
        return mode;
    }

    async function refreshStatus() {
        try {
            const res = await fetch('/api/v1/chatbot/status');
            if (!res.ok) return;
            const status = await res.json();
            if (modeBadge && status.activeMode) {
                modeBadge.textContent = formatModeLabel(status.activeMode);
            }
        } catch (_) {}
    }

    async function loadHistory() {
        await refreshStatus();
        if (loaded) return;
        loaded = true;
        try {
            const res = await fetch('/api/v1/chatbot/history');
            if (!res.ok) return;
            const data = await res.json();
            if (modeBadge && data.mode) {
                modeBadge.textContent = formatModeLabel(data.mode);
            }
            messagesBox.innerHTML = '';
            (data.messages || []).forEach(m => appendBubble(m.senderType, m.content, m.time));
            showWelcomeIfEmpty();
        } catch (_) {
            showWelcomeIfEmpty();
        }
    }

    async function sendPrompt(text) {
        if (busy || !text.trim()) return;
        const clean = text.trim();
        busy = true;
        appendBubble('USER', clean, '');
        input.value = '';

        const botBubble = appendBubble('BOT', 'Thinking...', '');
        const bodyEl = botBubble.firstElementChild;

        try {
            const res = await fetch('/api/v1/chatbot/stream', {
                method: 'POST',
                headers: getCsrfHeaders(),
                body: JSON.stringify({ message: clean, subjectId: null })
            });

            if (res.ok && res.body && typeof res.body.getReader === 'function') {
                const reader = res.body.getReader();
                const decoder = new TextDecoder();
                let buffer = '';
                let streamedText = '';
                let finalTime = '';

                while (true) {
                    const { value, done } = await reader.read();
                    if (done) break;
                    buffer += decoder.decode(value, { stream: true });

                    const lines = buffer.split(/\r?\n/);
                    buffer = lines.pop() || '';

                    for (const line of lines) {
                        if (!line.startsWith('data:')) continue;
                        const rawJson = line.slice(5).trim();
                        if (!rawJson) continue;
                        try {
                            const evt = JSON.parse(rawJson);
                            if (evt.mode && modeBadge) {
                                modeBadge.textContent = formatModeLabel(evt.mode);
                            }
                            if (evt.chunk) {
                                streamedText += evt.chunk;
                                bodyEl.textContent = streamedText + ' ▍';
                                messagesBox.scrollTop = messagesBox.scrollHeight;
                            }
                            if (evt.done) {
                                finalTime = evt.time || '';
                            }
                            if (evt.error) {
                                bodyEl.textContent = evt.error;
                            }
                        } catch (_) {}
                    }
                }

                if (streamedText) {
                    bodyEl.textContent = streamedText;
                    if (finalTime) {
                        const meta = document.createElement('div');
                        meta.className = 'vc-chatbot-time';
                        meta.textContent = finalTime;
                        botBubble.appendChild(meta);
                    }
                    messagesBox.scrollTop = messagesBox.scrollHeight;
                    return;
                }
            }

            // Fallback to JSON POST if streaming is unavailable
            const fallbackRes = await fetch('/api/v1/chatbot', {
                method: 'POST',
                headers: getCsrfHeaders(),
                body: JSON.stringify({ message: clean, subjectId: null })
            });
            const data = await fallbackRes.json();
            if (fallbackRes.ok && data.reply) {
                if (modeBadge && data.mode) {
                    modeBadge.textContent = data.mode === 'LOCAL' ? 'Course AI' : data.mode;
                }
                bodyEl.textContent = data.reply;
                if (data.time) {
                    const meta = document.createElement('div');
                    meta.className = 'vc-chatbot-time';
                    meta.textContent = data.time;
                    botBubble.appendChild(meta);
                }
            } else {
                bodyEl.textContent = data.error || 'Could not process your request right now.';
            }
        } catch (_) {
            bodyEl.textContent = 'Network error while contacting AI Tutor.';
        } finally {
            busy = false;
        }
    }

    toggleBtn.addEventListener('click', () => {
        const isOpen = !panel.classList.contains('d-none');
        panel.classList.toggle('d-none', isOpen);
        if (!isOpen) {
            loadHistory();
            input.focus();
        }
    });

    if (closeBtn) {
        closeBtn.addEventListener('click', () => panel.classList.add('d-none'));
    }

    if (clearBtn) {
        clearBtn.addEventListener('click', async () => {
            try {
                await fetch('/api/v1/chatbot/history', { method: 'DELETE', headers: getCsrfHeaders() });
                messagesBox.innerHTML = '';
                showWelcomeIfEmpty();
            } catch (_) {}
        });
    }

    form.addEventListener('submit', (e) => {
        e.preventDefault();
        sendPrompt(input.value);
    });

    document.querySelectorAll('.vc-chatbot-chip').forEach(chip => {
        chip.addEventListener('click', () => sendPrompt(chip.dataset.prompt || chip.textContent));
    });
})();

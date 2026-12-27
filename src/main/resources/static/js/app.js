document.addEventListener('DOMContentLoaded', () => {
    const sidebar = document.getElementById('appSidebar');
    const backdrop = document.getElementById('sidebarBackdrop');
    const toggleBtn = document.getElementById('sidebarToggle');

    if (toggleBtn && sidebar) {
        toggleBtn.addEventListener('click', () => {
            sidebar.classList.toggle('open');
            backdrop?.classList.toggle('show');
        });
    }
    const closeSidebar = () => {
        sidebar?.classList.remove('open');
        backdrop?.classList.remove('show');
    };
    if (backdrop && sidebar) {
        backdrop.addEventListener('click', closeSidebar);
    }
    if (sidebar) {
        sidebar.querySelectorAll('a.sidebar-link').forEach(link => {
            link.addEventListener('click', () => {
                if (window.innerWidth < 992) closeSidebar();
            });
        });
    }
    document.addEventListener('keydown', (e) => {
        if (e.key === 'Escape') closeSidebar();
    });

    // Auto-close collapsed public navbar on mobile when navigating via anchor or link
    const publicMenu = document.getElementById('publicNavbarMenu');
    if (publicMenu) {
        publicMenu.querySelectorAll('a.nav-link:not(.dropdown-toggle), a.dropdown-item, a.btn').forEach(link => {
            link.addEventListener('click', () => {
                if (publicMenu.classList.contains('show') && window.bootstrap?.Collapse) {
                    const collapse = bootstrap.Collapse.getOrCreateInstance(publicMenu, { toggle: false });
                    collapse.hide();
                }
            });
        });
    }

    // Auto-dismiss non-permanent flash alerts after 5.5s
    document.querySelectorAll('.alert-auto-dismiss').forEach(el => {
        setTimeout(() => {
            if (window.bootstrap?.Alert) {
                const bsAlert = bootstrap.Alert.getOrCreateInstance(el);
                bsAlert.close();
            }
        }, 5500);
    });

    // Confirmation prompts on forms with data-confirm
    document.querySelectorAll('form[data-confirm]').forEach(form => {
        form.addEventListener('submit', e => {
            const msg = form.getAttribute('data-confirm') || 'Are you sure you want to proceed?';
            if (!window.confirm(msg)) {
                e.preventDefault();
            }
        });
    });

    // Helper for quick demo fill on login screen
    document.querySelectorAll('[data-demo-email]').forEach(btn => {
        btn.addEventListener('click', () => {
            const emailInput = document.getElementById('email');
            const passInput = document.getElementById('password');
            if (emailInput && passInput) {
                emailInput.value = btn.getAttribute('data-demo-email');
                passInput.value = btn.getAttribute('data-demo-password');
            }
        });
    });

    // Scroll Reveal Animations using IntersectionObserver (with reliable anchor/viewport fallback)
    const revealEls = document.querySelectorAll('.reveal');
    const revealVisibleNow = () => {
        const vh = window.innerHeight || document.documentElement.clientHeight;
        revealEls.forEach(el => {
            if (el.classList.contains('is-visible')) return;
            const rect = el.getBoundingClientRect();
            if (rect.top < vh + 40 && rect.bottom > -40) {
                el.classList.add('is-visible');
            }
        });
    };

    if (revealEls.length > 0 && 'IntersectionObserver' in window) {
        const io = new IntersectionObserver((entries) => {
            entries.forEach(entry => {
                if (entry.isIntersecting) {
                    entry.target.classList.add('is-visible');
                    io.unobserve(entry.target);
                }
            });
        }, { threshold: 0.02, rootMargin: '40px 0px 40px 0px' });
        revealEls.forEach(el => io.observe(el));
        revealVisibleNow();
        window.addEventListener('hashchange', () => setTimeout(revealVisibleNow, 80));
        window.addEventListener('scroll', revealVisibleNow, { passive: true });
    } else {
        revealEls.forEach(el => el.classList.add('is-visible'));
    }

    // Smooth Animated Counters for .count-up elements
    const counters = document.querySelectorAll('[data-count-to]');
    if (counters.length > 0) {
        const animateCounter = (el) => {
            const target = parseFloat(el.getAttribute('data-count-to')) || 0;
            const decimals = parseInt(el.getAttribute('data-decimals') || '0', 10);
            const prefix = el.getAttribute('data-prefix') || '';
            const suffix = el.getAttribute('data-suffix') || '';
            const duration = 900;
            const start = performance.now();

            const step = (now) => {
                const progress = Math.min((now - start) / duration, 1);
                const eased = 1 - Math.pow(1 - progress, 3);
                const val = target * eased;
                el.textContent = prefix + val.toLocaleString('en-IN', {
                    minimumFractionDigits: decimals,
                    maximumFractionDigits: decimals
                }) + suffix;
                if (progress < 1) requestAnimationFrame(step);
            };
            requestAnimationFrame(step);
        };
        if ('IntersectionObserver' in window) {
            const cio = new IntersectionObserver((entries) => {
                entries.forEach(entry => {
                    if (entry.isIntersecting) {
                        animateCounter(entry.target);
                        cio.unobserve(entry.target);
                    }
                });
            }, { threshold: 0.1 });
            counters.forEach(c => cio.observe(c));
        } else {
            counters.forEach(animateCounter);
        }
    }
});

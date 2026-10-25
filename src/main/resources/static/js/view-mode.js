(function () {
    var STORAGE_KEY = 'sapargo.layout';
    var CHOICES = ['auto', 'desktop', 'mobile'];
    var DESKTOP_VIEWPORT = 'width=1200';
    var root = document.documentElement;
    var narrow = window.matchMedia('(max-width: 767px)');
    var viewport = document.querySelector('meta[name="viewport"]');
    var deviceViewport = viewport ? viewport.getAttribute('content') : null;
    var phoneScreen = Math.min(window.screen.width, window.screen.height) < 768;

    function readChoice() {
        try {
            var value = localStorage.getItem(STORAGE_KEY);
            return CHOICES.indexOf(value) >= 0 ? value : 'auto';
        } catch (error) {
            return 'auto';
        }
    }

    function storeChoice(choice) {
        try {
            if (choice === 'auto') localStorage.removeItem(STORAGE_KEY);
            else localStorage.setItem(STORAGE_KEY, choice);
        } catch (error) {
            return;
        }
    }

    function apply() {
        var choice = readChoice();
        if (viewport && deviceViewport) {
            viewport.setAttribute('content', choice === 'desktop' && phoneScreen ? DESKTOP_VIEWPORT : deviceViewport);
        }
        var layout = choice === 'auto' ? (narrow.matches ? 'mobile' : 'desktop') : choice;
        var changed = root.dataset.layout !== layout || root.dataset.layoutChoice !== choice;
        root.dataset.layout = layout;
        root.dataset.layoutChoice = choice;
        if (changed) document.dispatchEvent(new CustomEvent('sapargo:layout', { detail: { choice: choice, layout: layout } }));
    }

    if (narrow.addEventListener) narrow.addEventListener('change', apply);
    else if (narrow.addListener) narrow.addListener(apply);
    window.addEventListener('storage', function (event) {
        if (event.key === STORAGE_KEY) apply();
    });

    window.sapargoLayout = {
        choices: CHOICES.slice(),
        getChoice: readChoice,
        getLayout: function () { return root.dataset.layout; },
        setChoice: function (choice) {
            if (CHOICES.indexOf(choice) < 0) return;
            storeChoice(choice);
            apply();
        }
    };

    apply();
})();

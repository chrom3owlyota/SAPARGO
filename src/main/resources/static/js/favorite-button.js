import { featureServices } from './features.js';
import { appIcon } from './icons.js';
import { setText } from './i18n.js';
import { h, notifyError, runBusy } from './ui.js';

export function createFavoriteButton({ account, publication }) {
    const adapter = featureServices.favorites;
    if (!account || !publication?.type || !publication?.id ||
        !['getSaved', 'add', 'remove'].every(method => typeof adapter?.[method] === 'function')) return null;

    const label = h('span');
    const button = h('button', {
        type: 'button', class: 'sg-btn sg-btn--outline sg-btn--sm favorite-button',
        disabled: true, 'aria-pressed': 'false'
    }, appIcon('heart', 18), label);
    let saved;
    let loaded = false;
    update();
    load();

    async function load() {
        await runBusy(button, async () => {
            try {
                saved = await adapter.getSaved(publication);
                if (saved !== null && !saved?.id) throw new Error('Invalid saved publication');
                loaded = true;
            } catch (error) {
                notifyError(error);
            }
            update();
        });
    }

    function update() {
        button.setAttribute('aria-pressed', String(Boolean(saved)));
        button.classList.toggle('is-saved', Boolean(saved));
        setText(label, loaded ? saved ? 'future.favorites.remove' : 'future.favorites.add' : 'future.favorites.retry');
    }

    button.addEventListener('click', () => {
        if (!loaded) { load(); return; }
        runBusy(button, async () => {
            try {
                if (saved) {
                    await adapter.remove(saved.id);
                    saved = null;
                } else {
                    const result = await adapter.add(publication);
                    if (!result?.id) throw new Error('Missing saved publication');
                    saved = result;
                }
                update();
            } catch (error) {
                notifyError(error);
            }
        });
    });
    return button;
}

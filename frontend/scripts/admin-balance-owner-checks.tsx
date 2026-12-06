import assert from 'node:assert/strict';
import { act } from 'react';
import { createRoot } from 'react-dom/client';
import { MemoryRouter } from 'react-router';
import { LanguageProvider } from '../src/i18n';
import { ActionRows, balanceOwner } from '../src/admin/ActionRows';
import type { AdminAction } from '../src/admin/types';
import ru from '../src/i18n/ru.json';
import kg from '../src/i18n/kg.json';

const topUp = (id: string, userId: string, user: { id: string; name: string } | null): AdminAction => ({
    id,
    admin: { id: 'admin', name: 'Админ' },
    action: 'BALANCE_TOPPED_UP',
    reason: 'Наличные',
    createdAt: '2026-11-26T09:00:00Z',
    targetType: 'BALANCE_OPERATION',
    targetKind: 'TOP_UP',
    userId,
    user,
    targetId: 'operation-' + id,
    changes: { amount: '100.00' },
});

export async function run() {
    for (const dictionary of [ru, kg]) {
        assert.ok(dictionary.admin.actionAdmin);
        assert.ok(dictionary.admin.balanceOwner);
    }
    const first = topUp('1', 'driver-1', { id: 'driver-1', name: 'Азамат' });
    const second = topUp('2', 'driver-2', { id: 'driver-2', name: 'Бакыт' });
    const unnamed = topUp('3', 'driver-3', null);
    assert.equal(balanceOwner(first), 'Азамат');
    assert.equal(balanceOwner(unnamed), 'ID driver-3');
    assert.equal(balanceOwner({ ...first, targetType: 'REVIEW' }), null);

    const lifted: AdminAction = {
        ...topUp('4', 'driver-4', null),
        action: 'VEHICLE_RESTRICTION_LIFTED',
        targetType: 'VEHICLE',
        targetKind: 'VEHICLE',
        targetId: 'vehicle-4',
        changes: { restrictedSince: '2025-10-28T13:02:26.780254+06:00' },
    };
    const root = createRoot(document.getElementById('root')!);
    try {
        await act(async () =>
            root.render(
                <LanguageProvider>
                    <MemoryRouter>
                        <ActionRows items={[first, second, unnamed, lifted]} />
                    </MemoryRouter>
                </LanguageProvider>,
            ),
        );
        const cards = [...document.querySelectorAll('.admin-history')];
        assert.equal(cards.length, 4);
        const since = cards[3].querySelector('.aw-fields dd')!.textContent!;
        assert.doesNotMatch(since, /2025-10-28|T13/, 'Change dates use the interface format');
        assert.match(since, /28 окт\.?.*13:02/);
        const owners = cards.slice(0, 3).map((card) => card.querySelector('.aw-owner strong')?.textContent);
        assert.deepEqual(owners, ['Азамат', 'Бакыт', 'ID driver-3']);
        for (const card of cards.slice(0, 3)) {
            assert.ok(card.querySelector('.aw-actor')!.textContent!.includes(ru.admin.actionAdmin));
            assert.ok(card.querySelector('.aw-actor')!.textContent!.includes('Админ'));
            assert.ok(!card.querySelector('.aw-actor')!.textContent!.includes('Азамат'));
        }
        const link = cards[1].querySelector('a');
        assert.ok(link, 'Link to the balance operation');
        assert.ok(link.getAttribute('href')!.includes('id=driver-2'));
        assert.ok(link.getAttribute('href')!.includes('operation=operation-2'));
    } finally {
        await act(async () => root.unmount());
    }
}

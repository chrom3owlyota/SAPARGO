import assert from 'node:assert/strict';
import { act } from 'react';
import { createRoot } from 'react-dom/client';
import { LanguageProvider, useLanguage } from '../src/i18n';
import { Money, useMoney } from '../src/components/ui';

const cases = [
    { amount: '1234.50', balance: '1234.50' },
    { amount: '-200.00', balance: '-150.00' },
    { amount: '1000000.05', balance: '2500000.00' },
];

function Notice({ amount, balance }: { amount: string; balance: string }) {
    const { t } = useLanguage();
    const money = useMoney();
    return (
        <article>
            <p className="notice">
                {t('adminBalances.done', { amount: money(amount), balance: money(balance) })}
            </p>
            <p className="card-amount">
                <Money value={amount} />
            </p>
            <p className="card-balance">
                <Money value={balance} />
            </p>
        </article>
    );
}

export async function run() {
    const root = createRoot(document.getElementById('root')!);
    try {
        for (const language of ['ru', 'ky']) {
            localStorage.setItem('sapargo.language', language);
            await act(async () =>
                root.render(
                    <LanguageProvider key={language}>
                        {cases.map((item) => (
                            <Notice key={item.amount} {...item} />
                        ))}
                    </LanguageProvider>,
                ),
            );
            const articles = [...document.querySelectorAll('article')];
            assert.equal(articles.length, cases.length);
            for (const article of articles) {
                const notice = article.querySelector('.notice')!.textContent!;
                const amount = article.querySelector('.card-amount')!.textContent!;
                const balance = article.querySelector('.card-balance')!.textContent!;
                assert.ok(notice.includes(amount), `${language}: amount "${amount}" in "${notice}"`);
                assert.ok(notice.includes(balance), `${language}: balance "${balance}" in "${notice}"`);
                assert.equal((notice.match(/сом/g) || []).length, 2, `${language}: currency once per sum`);
                assert.doesNotMatch(notice, /\d\.\d{2}\b/, `${language}: raw API string`);
            }
            const fractional = articles[0].querySelector('.notice')!.textContent!;
            assert.match(fractional, language === 'ru' ? /Операция проведена/ : /Операция аткарылды/);
            assert.match(fractional, /1\s?234,5 сом/u, `${language}: fractional sum`);
            const negative = articles[1].querySelector('.notice')!.textContent!;
            assert.match(negative, /[-−]200 сом/u, `${language}: debit keeps its sign`);
            assert.match(negative, /[-−]150 сом/u, `${language}: negative balance`);
        }
    } finally {
        await act(async () => root.unmount());
    }
}
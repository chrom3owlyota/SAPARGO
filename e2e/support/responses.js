const { expect } = require('@playwright/test');

async function change(page, pathname, action, expected = 200, { readBody = true } = {}) {
    const result = page.waitForResponse(response =>
        new URL(response.url()).pathname === pathname && ['POST', 'PATCH'].includes(response.request().method())
    ).then(async response => {
        const actual = response.status();
        if (actual !== expected) {
            const body = await response.text().catch(() => 'Тело ответа недоступно после перехода страницы');
            expect(actual, `${pathname}: ${body}`).toBe(expected);
        }
        if (actual === 204 || !readBody) return null;
        return response.json();
    });
    const [data] = await Promise.all([result, action()]);
    return data;
}

module.exports = { change };

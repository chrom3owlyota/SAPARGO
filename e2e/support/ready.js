const { request } = require('@playwright/test');

module.exports = async config => {
    const baseURL = config.projects[0].use.baseURL;
    const api = await request.newContext({ baseURL, timeout: 15000 });
    try {
        for (const path of ['/api/csrf', '/api/trips?page=0&size=1', '/api/directions/popular']) {
            const response = await api.get(path);
            if (!response.ok()) throw new Error(`${path}: HTTP ${response.status()}`);
            const data = await response.json();
            if (path === '/api/csrf' ? !data.token || !data.headerName : !Array.isArray(data.items)) {
                throw new Error(`${path}: неожиданный ответ сервера`);
            }
        }
        console.log(`Приложение: ${baseURL}`);
        if (process.env.E2E_PERSISTENCE !== '1') console.log(`Сохранённые сценарии: ${process.env.E2E_RUN_DIR}`);
    } catch (error) {
        throw new Error(`Не удалось проверить сервер SaparGO. Запустите приложение с локальной тестовой PostgreSQL в другом терминале. ${error.message}`);
    } finally {
        await api.dispose();
    }
};

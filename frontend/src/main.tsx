import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { BrowserRouter } from 'react-router';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { LanguageProvider } from './i18n';
import { LayoutProvider } from './layout';
import { SessionProvider } from './session';
import App from './App';
import './styles/common.css';
import './styles/auth.css';
import './styles/feed.css';
import './styles/orders.css';
import './styles/profile.css';
import './styles/account-sections.css';
import './styles/publication-details.css';
import './styles/publication-form.css';
import './styles/reviews.css';
import './styles/map.css';
import './styles/mobile.css';
import './styles/react.css';
import './styles/integration.css';
import './styles/refinements.css';
import './styles/balance.css';
import './styles/admin-settings.css';
import './styles/chat.css';
import './styles/ui-fixes.css';
import './styles/notifications.css';
import './styles/search.css';
import './styles/creation.css';
import './styles/home-cards.css';
import './styles/profile-hero.css';
import './styles/favorites.css';
import './styles/header.css';
import './styles/balance-history.css';

const client = new QueryClient({
    defaultOptions: { queries: { staleTime: 15_000, retry: false, refetchOnWindowFocus: true } },
});
document.body.classList.add('is-ready');
createRoot(document.getElementById('root')!).render(
    <StrictMode>
        <QueryClientProvider client={client}>
            <LanguageProvider>
                <LayoutProvider>
                    <SessionProvider>
                        <BrowserRouter>
                            <App />
                        </BrowserRouter>
                    </SessionProvider>
                </LayoutProvider>
            </LanguageProvider>
        </QueryClientProvider>
    </StrictMode>,
);
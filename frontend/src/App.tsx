import { Component, Suspense, lazy, useEffect, useRef, type ErrorInfo, type ReactNode } from 'react';
import { Navigate, Route, Routes, useLocation, useNavigationType, useSearchParams } from 'react-router';
import { useSession } from './session';
import { Shell } from './components/Shell';
import { State } from './components/ui';
import { useLanguage } from './i18n';

const MapDemo = lazy(() => import('./pages/MapDemoPage'));
const Create = lazy(() => import('./pages/CreatePage'));
const PublicProfile = lazy(() => import('./pages/PublicProfilePage'));
const Details = lazy(() => import('./pages/DetailsPage'));
const Feature = lazy(() => import('./pages/FeaturePage'));
const Home = lazy(() => import('./pages/HomePage'));
const Search = lazy(() => import('./pages/SearchPage'));
const My = lazy(() => import('./pages/MyPage'));
const Profile = lazy(() => import('./pages/ProfilePage'));
const Auth = lazy(() => import('./pages/AuthPage'));

function SessionGate({ children, required = false }: { children: ReactNode; required?: boolean }) {
    const { account, pending, error, refresh } = useSession();
    const location = useLocation();
    if (pending) return <State />;
    if (error)
        return (
            <State
                state="error"
                title="accountState.loadError"
                retry={() => {
                    void refresh().catch(() => undefined);
                }}
            />
        );
    if (required && !account)
        return (
            <Navigate
                replace
                to={`/login.html?${new URLSearchParams({ next: location.pathname + location.search + location.hash })}`}
            />
        );
    return children;
}
function Feed() {
    const [params] = useSearchParams();
    return params.get('view') === 'search' ? <Search /> : params.get('view') === 'my' ? <My /> : <Home />;
}
function NavigationEffects() {
    const location = useLocation();
    const type = useNavigationType();
    const positions = useRef(new Map<string, number>());
    const { t } = useLanguage();
    useEffect(() => {
        const key = location.key;
        let observer: MutationObserver | undefined;
        let frame = 0;
        const restore = () => {
            if (location.hash) {
                let id: string;
                try {
                    id = decodeURIComponent(location.hash.slice(1));
                } catch {
                    return true;
                }
                const target = document.getElementById(id);
                if (!target) return false;
                if (target instanceof HTMLDetailsElement) target.open = true;
                target.scrollIntoView({ block: 'start' });
            } else window.scrollTo(0, type === 'POP' ? positions.current.get(key) || 0 : 0);
            return true;
        };
        frame = requestAnimationFrame(() => {
            if (restore()) return;
            observer = new MutationObserver(() => {
                if (restore()) observer?.disconnect();
            });
            observer.observe(document.getElementById('sg-main')!, { childList: true, subtree: true });
        });
        return () => {
            positions.current.set(key, window.scrollY);
            cancelAnimationFrame(frame);
            observer?.disconnect();
        };
    }, [location.key]);
    useEffect(() => {
        document.title = `${t(location.pathname.includes('profile') ? 'nav.profile' : new URLSearchParams(location.search).get('view') === 'search' ? 'nav.search' : 'nav.home')} · SaparGo`;
    });
    return null;
}
class PageError extends Component<{ children: ReactNode }, { failed: boolean }> {
    state = { failed: false };
    static getDerivedStateFromError() {
        return { failed: true };
    }
    componentDidCatch(error: Error, info: ErrorInfo) {
        console.error('Page render failed', error, info.componentStack);
    }
    render() {
        return this.state.failed ? (
            <State state="error" retry={() => window.location.reload()} />
        ) : (
            this.props.children
        );
    }
}
export default function App() {
    const location = useLocation();
    return (
        <Shell>
            <PageError key={location.pathname}>
                <Suspense fallback={<State />}>
                    <NavigationEffects />
                    <Routes>
                        <Route path="/map-demo.html" element={<MapDemo />} />
                        <Route
                            path="/"
                            element={
                                <SessionGate>
                                    <Feed />
                                </SessionGate>
                            }
                        />
                        <Route
                            path="/index.html"
                            element={<Navigate replace to={`/${location.search}${location.hash}`} />}
                        />
                        <Route
                            path="/create.html"
                            element={
                                <SessionGate required>
                                    <Create />
                                </SessionGate>
                            }
                        />
                        <Route
                            path="/details.html"
                            element={
                                <SessionGate>
                                    <Details />
                                </SessionGate>
                            }
                        />
                        <Route path="/user.html" element={<PublicProfile />} />
                        <Route
                            path="/profile.html"
                            element={
                                <SessionGate required>
                                    <Profile />
                                </SessionGate>
                            }
                        />
                        <Route path="/login.html" element={<Auth key="login" />} />
                        <Route path="/register.html" element={<Auth key="register" register />} />
                        <Route
                            path="/auth.html"
                            element={<Navigate replace to={`/login.html${location.search}`} />}
                        />
                        {(['notifications', 'favorites', 'admin', 'animals'] as const).map((feature) => (
                            <Route
                                key={feature}
                                path={`/${feature}.html`}
                                element={
                                    <SessionGate>
                                        <Feature feature={feature} />
                                    </SessionGate>
                                }
                            />
                        ))}
                        <Route path="/forgot-password.html" element={<Feature feature="password" />} />
                        <Route path="/reset-password.html" element={<Feature feature="reset-password" />} />
                        <Route path="*" element={<State state="error" title="errors.not_found" />} />
                    </Routes>
                </Suspense>
            </PageError>
        </Shell>
    );
}

import { Component, Suspense, lazy, type ErrorInfo, type ReactNode } from 'react';
import { Navigate, Route, Routes, useLocation, useSearchParams } from 'react-router';
import { useSession } from './session';
import { Shell } from './components/Shell';
import { NotFound, State } from './components/ui';
import { NavigationEffects } from './navigation/NavigationEffects';
import Home from './pages/HomePage';
import Search from './pages/SearchPage';
import My from './pages/MyPage';
import Profile from './pages/ProfilePage';
import Auth from './pages/AuthPage';
import { SearchReturnProvider } from './navigation/searchReturn';

const MapDemo = lazy(() => import('./pages/MapDemoPage'));
const Create = lazy(() => import('./pages/CreatePage'));
const PublicProfile = lazy(() => import('./pages/PublicProfilePage'));
const Details = lazy(() => import('./pages/DetailsPage'));
const Notifications = lazy(() => import('./pages/NotificationsPage'));
const Complaints = lazy(() => import('./pages/ComplaintsPage'));
const Balance = lazy(() => import('./pages/BalancePage'));
const Favorites = lazy(() => import('./pages/FavoritesPage'));
const Admin = lazy(() => import('./pages/AdminPage'));
const Password = lazy(() => import('./pages/PasswordPage'));
const Messages = lazy(() => import('./pages/MessagesPage'));

function Animals() {
    const [params] = useSearchParams();
    const { role } = useSession();
    return (
        <Navigate
            replace
            to={
                params.get('view') === 'search' || role === 'driver'
                    ? '/?view=search&mode=animals'
                    : '/create.html?type=animals'
            }
        />
    );
}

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
        <SearchReturnProvider>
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
                                path="/messages.html"
                                element={
                                    <SessionGate required>
                                        <Messages />
                                    </SessionGate>
                                }
                            />
                            <Route
                                path="/profile.html"
                                element={
                                    <SessionGate required>
                                        <Profile />
                                    </SessionGate>
                                }
                            />
                            <Route
                                path="/complaints.html"
                                element={
                                    <SessionGate required>
                                        <Complaints />
                                    </SessionGate>
                                }
                            />
                            <Route
                                path="/balance.html"
                                element={
                                    <SessionGate required>
                                        <Balance />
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
                                            {feature === 'notifications' ? (
                                                <Notifications />
                                            ) : feature === 'favorites' ? (
                                                <Favorites />
                                            ) : feature === 'admin' ? (
                                                <Admin />
                                            ) : (
                                                <Animals />
                                            )}
                                        </SessionGate>
                                    }
                                />
                            ))}
                            <Route
                                path="/admin-user.html"
                                element={
                                    <Navigate
                                        replace
                                        to={`/admin.html?tab=users&${location.search.slice(1)}`}
                                    />
                                }
                            />
                            <Route path="/forgot-password.html" element={<Password key="forgot" />} />
                            <Route path="/reset-password.html" element={<Password key="reset" reset />} />
                            <Route path="*" element={<NotFound />} />
                        </Routes>
                    </Suspense>
                </PageError>
            </Shell>
        </SearchReturnProvider>
    );
}

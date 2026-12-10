import { Component, Suspense, lazy, type ErrorInfo, type ReactNode } from 'react';
import { Navigate, Outlet, Route, Routes, useLocation, useSearchParams } from 'react-router';
import { useSession } from './session';
import { Shell } from './components/Shell';
import { NotFound, State } from './components/ui';
import { NavigationEffects } from './navigation/NavigationEffects';
import Home from './pages/HomePage';
import Search from './pages/SearchPage';
import My from './pages/MyPage';
import Profile from './pages/ProfilePage';
import Auth, { safeNext } from './pages/AuthPage';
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

function RequireAccount({ children }: { children: ReactNode }) {
    const { account } = useSession();
    const location = useLocation();
    if (!account)
        return (
            <Navigate
                replace
                to={`/login.html?${new URLSearchParams({ next: location.pathname + location.search + location.hash })}`}
            />
        );
    return children;
}

function NonAdminRoutes() {
    const { isAdmin } = useSession();
    const { pathname } = useLocation();
    const [params] = useSearchParams();
    if (!isAdmin) return <Outlet />;
    const next = pathname === '/login.html' || pathname === '/auth.html' ? params.get('next') : null;
    return <Navigate replace to={safeNext(next, true)} />;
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
    const { pending, error, refresh } = useSession();
    const location = useLocation();
    if (pending) return <State />;
    if (error)
        return (
            <State
                state="error"
                title="accountState.loadError"
                retry={() => void refresh().catch(() => undefined)}
            />
        );
    return (
        <SearchReturnProvider>
            <Shell>
                <PageError key={location.pathname}>
                    <Suspense fallback={<State />}>
                        <NavigationEffects />
                        <Routes>
                            <Route
                                path="/profile.html"
                                element={
                                    <RequireAccount>
                                        <Profile />
                                    </RequireAccount>
                                }
                            />
                            <Route path="/admin.html" element={<Admin />} />
                            <Route
                                path="/admin-user.html"
                                element={
                                    <Navigate
                                        replace
                                        to={`/admin.html?tab=users&${location.search.slice(1)}`}
                                    />
                                }
                            />
                            <Route element={<NonAdminRoutes />}>
                                <Route path="/" element={<Feed />} />
                                <Route
                                    path="/index.html"
                                    element={<Navigate replace to={`/${location.search}${location.hash}`} />}
                                />
                                <Route path="/map-demo.html" element={<MapDemo />} />
                                <Route
                                    path="/create.html"
                                    element={
                                        <RequireAccount>
                                            <Create />
                                        </RequireAccount>
                                    }
                                />
                                <Route path="/details.html" element={<Details />} />
                                <Route path="/user.html" element={<PublicProfile />} />
                                <Route
                                    path="/messages.html"
                                    element={
                                        <RequireAccount>
                                            <Messages />
                                        </RequireAccount>
                                    }
                                />
                                <Route
                                    path="/complaints.html"
                                    element={
                                        <RequireAccount>
                                            <Complaints />
                                        </RequireAccount>
                                    }
                                />
                                <Route
                                    path="/balance.html"
                                    element={
                                        <RequireAccount>
                                            <Balance />
                                        </RequireAccount>
                                    }
                                />
                                <Route path="/login.html" element={<Auth key="login" />} />
                                <Route path="/register.html" element={<Auth key="register" register />} />
                                <Route
                                    path="/auth.html"
                                    element={<Navigate replace to={`/login.html${location.search}`} />}
                                />
                                <Route path="/notifications.html" element={<Notifications />} />
                                <Route path="/favorites.html" element={<Favorites />} />
                                <Route path="/animals.html" element={<Animals />} />
                                <Route path="/forgot-password.html" element={<Password key="forgot" />} />
                                <Route path="/reset-password.html" element={<Password key="reset" reset />} />
                                <Route path="*" element={<NotFound />} />
                            </Route>
                        </Routes>
                    </Suspense>
                </PageError>
            </Shell>
        </SearchReturnProvider>
    );
}

import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { AuthProvider, useAuth } from './auth/AuthContext';
import { Layout } from './components/Layout';
import { AnimeGridSkeleton } from './components/Skeletons';
import { ToastProvider } from './components/ui';
import { I18nProvider } from './i18n/I18nContext';
import { AnimeDetailPage } from './pages/AnimeDetailPage';
import { AuthCallbackPage } from './pages/AuthCallbackPage';
import { DiscoveryPage } from './pages/DiscoveryPage';
import { ExplorePage } from './pages/ExplorePage';
import { FriendsPage } from './pages/FriendsPage';
import { InboxPage } from './pages/InboxPage';
import { MyListPage } from './pages/MyListPage';
import { NewsPage } from './pages/NewsPage';
import { NotificationsPage } from './pages/NotificationsPage';
import { OnboardingPage } from './pages/OnboardingPage';
import { PendingDeletionPage } from './pages/PendingDeletionPage';
import { ProfilePage } from './pages/ProfilePage';
import { SettingsPage } from './pages/SettingsPage';

const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      retry: 1,
      refetchOnWindowFocus: false,
    },
  },
});

function AppRoutes() {
  const { user, loading } = useAuth();

  if (loading) {
    return (
      <Layout>
        <AnimeGridSkeleton count={6} />
      </Layout>
    );
  }

  // Enforce ADR-007 account lifecycle gates in UI (Feedback Nivel 5: Full Page)
  if (user?.accountStatus === 'PENDING_ONBOARDING') {
    return (
      <Layout>
        <OnboardingPage />
      </Layout>
    );
  }

  if (user?.accountStatus === 'PENDING_DELETION') {
    return (
      <Layout>
        <PendingDeletionPage />
      </Layout>
    );
  }

  const isActive = user?.accountStatus === 'ACTIVE';

  return (
    <Layout>
      <Routes>
        <Route path="/" element={<ExplorePage />} />
        <Route path="/anime/:animeId" element={<AnimeDetailPage />} />
        <Route path="/auth/callback" element={<AuthCallbackPage />} />

        <Route path="/list" element={isActive ? <MyListPage /> : <Navigate to="/" replace />} />
        <Route path="/inbox" element={isActive ? <InboxPage /> : <Navigate to="/" replace />} />
        <Route path="/discovery" element={isActive ? <DiscoveryPage /> : <Navigate to="/" replace />} />
        <Route path="/news" element={isActive ? <NewsPage /> : <Navigate to="/" replace />} />
        <Route path="/friends" element={isActive ? <FriendsPage /> : <Navigate to="/" replace />} />
        <Route path="/notifications" element={isActive ? <NotificationsPage /> : <Navigate to="/" replace />} />
        <Route path="/profile" element={isActive ? <ProfilePage /> : <Navigate to="/" replace />} />
        <Route path="/users/:username" element={isActive ? <ProfilePage /> : <Navigate to="/" replace />} />
        <Route path="/settings" element={isActive ? <SettingsPage /> : <Navigate to="/" replace />} />
        <Route path="*" element={<Navigate to="/" replace />} />
      </Routes>
    </Layout>
  );
}

export function App() {
  return (
    <QueryClientProvider client={queryClient}>
      <I18nProvider>
        <ToastProvider>
          <AuthProvider>
            <BrowserRouter>
              <AppRoutes />
            </BrowserRouter>
          </AuthProvider>
        </ToastProvider>
      </I18nProvider>
    </QueryClientProvider>
  );
}

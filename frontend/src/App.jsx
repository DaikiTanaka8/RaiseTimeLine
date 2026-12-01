import { Route, Routes } from 'react-router'
import AppLayout from './components/AppLayout.jsx'
import GuestOnly from './components/GuestOnly.jsx'
import RequireAuth from './components/RequireAuth.jsx'
import FollowListRoute from './pages/FollowListPage.jsx'
import HomePage from './pages/HomePage.jsx'
import LoginPage from './pages/LoginPage.jsx'
import NotFoundPage from './pages/NotFoundPage.jsx'
import PostDetailRoute from './pages/PostDetailPage.jsx'
import ProfileEditPage from './pages/ProfileEditPage.jsx'
import ProfileRoute from './pages/ProfilePage.jsx'
import SearchPage from './pages/SearchPage.jsx'
import SignupPage from './pages/SignupPage.jsx'

/** ルーティング（docs/画面設計.md の S01〜S09）. ログイン後の画面は AppLayout の中に表示する. */
export default function App() {
  return (
    <Routes>
      {/* ログイン済みなら S03 へリダイレクト */}
      <Route element={<GuestOnly />}>
        <Route path="/login" element={<LoginPage />} />
        <Route path="/signup" element={<SignupPage />} />
      </Route>
      {/* 未ログインなら S01 へリダイレクト */}
      <Route element={<RequireAuth />}>
        <Route element={<AppLayout />}>
          <Route path="/" element={<HomePage />} />
          <Route path="/posts/:id" element={<PostDetailRoute />} />
          <Route path="/users/:handle" element={<ProfileRoute />} />
          <Route path="/users/:handle/following" element={<FollowListRoute tab="following" />} />
          <Route path="/users/:handle/followers" element={<FollowListRoute tab="followers" />} />
          <Route path="/settings/profile" element={<ProfileEditPage />} />
          <Route path="/search" element={<SearchPage />} />
        </Route>
      </Route>
      {/* S09. ログインしていなくても表示する */}
      <Route path="*" element={<NotFoundPage />} />
    </Routes>
  )
}

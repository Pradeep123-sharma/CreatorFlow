import { LandingPage } from './pages/LandingPage'
import { AuthPage } from './pages/AuthPage'
import { ConnectInstagramPage } from './pages/ConnectInstagramPage'

export function App() {
  const path = window.location.pathname

  if (path === '/login') {
    return <AuthPage mode="login" />
  }

  if (path === '/register') {
    return <AuthPage mode="register" />
  }

  if (path === '/connect-instagram') {
    return <ConnectInstagramPage />
  }

  return <LandingPage />
}

export default App

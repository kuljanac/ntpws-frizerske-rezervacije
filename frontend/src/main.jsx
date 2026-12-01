import { useEffect, useState } from 'react'
import { createRoot } from 'react-dom/client'
import { BrowserRouter, Link, NavLink, Navigate, Route, Routes, useLocation } from 'react-router-dom'
import { HomePage, ManageBooking } from './booking.jsx'
import { AuthPage } from './auth.jsx'
import { AdminPage } from './admin.jsx'
import { CmsPage, NewsArticle, NewsPage } from './news.jsx'
import { AboutPage, ProfilePage } from './project.jsx'
import './styles.css'

function App() {
  const [session, setSession] = useState(null)
  const location = useLocation()
  const isAdmin = session?.account.role === 'ADMIN'
  const canEdit = isAdmin || session?.account.role === 'EDITOR'

  useEffect(() => {
    if (location.pathname === '/' && ['#usluge', '#rezervacija'].includes(location.hash)) {
      document.getElementById(location.hash.slice(1))?.scrollIntoView()
    } else if (!location.hash) {
      window.scrollTo(0, 0)
    }
  }, [location.pathname, location.hash])

  return <>
    <a className="skip" href="#main">Prijeđi na sadržaj</a>
    <header className="site-header">
      <div className="container header-content">
        <Link to="/" className="brand">atelje<span>.</span><small>FRIZERSKI SALON</small></Link>
        <nav aria-label="Glavna navigacija">
          <Link to="/#usluge">Usluge</Link>
          <NavLink to="/novosti">Novosti</NavLink>
          <NavLink to="/upravljanje">Moja rezervacija</NavLink>
          <NavLink to="/o-projektu">O projektu</NavLink>
          {session && <NavLink to="/profil">Moj profil</NavLink>}
          {isAdmin && <NavLink to="/admin">Administracija</NavLink>}
          {canEdit && <NavLink to="/cms">CMS</NavLink>}
        </nav>
        {session
          ? <button type="button" className="button secondary" onClick={() => setSession(null)}>Odjava</button>
          : <NavLink className="button secondary" to="/prijava">Prijava</NavLink>}
      </div>
    </header>
    <main id="main">
      <Routes>
        <Route path="/" element={<HomePage email={session?.account.email} />} />
        <Route path="/upravljanje" element={<ManageBooking />} />
        <Route path="/novosti" element={<NewsPage />} />
        <Route path="/novosti/:id" element={<NewsArticle />} />
        <Route path="/o-projektu" element={<AboutPage />} />
        <Route path="/profil" element={session
          ? <ProfilePage session={session} setSession={setSession} />
          : <Restricted session={session} />} />
        <Route path="/prijava" element={<AuthPage key="login" session={session} setSession={setSession} />} />
        <Route path="/registracija" element={<AuthPage key="register" register session={session} setSession={setSession} />} />
        <Route path="/admin" element={isAdmin ? <AdminPage auth={session.auth} /> : <Restricted session={session} />} />
        <Route path="/cms" element={canEdit ? <CmsPage auth={session.auth} isAdmin={isAdmin} /> : <Restricted session={session} />} />
        <Route path="*" element={<div className="container page"><h1>Stranica nije pronađena</h1>
          <Link to="/">Povratak na početnu</Link></div>} />
      </Routes>
    </main>
    <footer className="site-footer">
      <div className="container footer-content">
        <Link to="/" className="brand">atelje<span>.</span></Link>
        <span>Studentski projekt · TVZ 2026./2027.</span>
      </div>
    </footer>
  </>
}

function Restricted({ session }) {
  if (!session) return <Navigate to="/prijava" replace />
  return <div className="container page"><h1>Pristup je ograničen</h1>
    <p>Ova stranica nije dostupna vašem korisničkom računu.</p><Link to="/">Povratak na početnu</Link>
  </div>
}

createRoot(document.getElementById('root')).render(<BrowserRouter><App /></BrowserRouter>)

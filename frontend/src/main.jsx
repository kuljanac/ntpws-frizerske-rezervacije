// Ulazna točka React aplikacije: učitava tekstove sučelja i postojeću prijavu, zatim iscrtava App sa
// zaglavljem, navigacijom i rutama (React Router). Same stranice su u ostalim modulima.
import { setSiteText, text } from './site-text.js'
import { useEffect, useState } from 'react'
import { createRoot } from 'react-dom/client'
import { BrowserRouter, Link, NavLink, Navigate, Route, Routes, useLocation, useNavigate } from 'react-router-dom'
import { HomePage, ManageBooking } from './booking.jsx'
import { AuthPage } from './auth.jsx'
import { AdminPage } from './admin.jsx'
import { CmsPage, NewsArticle, NewsPage } from './news.jsx'
import { AboutPage, ProfilePage } from './project.jsx'
import './styles.css'
import { api, SESSION_ENDED } from './api.js'

// Glavna komponenta: navigacija ovisno o ulozi (Moj profil za prijavljene, Administracija za ADMIN, CMS za
// ADMIN i EDITOR), rute stranica i odjava. /profil, /admin i /cms bez odgovarajuće prijave prikazuju Restricted.
function App({ initialAccount }) {
  // The session itself lives in an HttpOnly cookie; React keeps only the account it belongs to.
  const [session, setSession] = useState(initialAccount ? { account: initialAccount } : null)
  const location = useLocation()
  const navigate = useNavigate()
  const isAdmin = session?.account.role === 'ADMIN'
  const canEdit = isAdmin || session?.account.role === 'EDITOR'

  // Kad api() dobije 401 (deaktivacija, promjena lozinke, istek sesije), sučelje prelazi u stanje odjave.
  useEffect(() => {
    const ended = () => setSession(null)
    window.addEventListener(SESSION_ENDED, ended)
    return () => window.removeEventListener(SESSION_ENDED, ended)
  }, [])

  async function logout() {
    // The local view signs out even if the server is unreachable; the cookie then expires on its own.
    await api('/auth/logout', { method: 'POST' }).catch(() => {})
    setSession(null)
    navigate('/')
  }

  useEffect(() => {
    if (location.pathname === '/' && ['#usluge', '#rezervacija'].includes(location.hash)) {
      document.getElementById(location.hash.slice(1))?.scrollIntoView()
    } else if (!location.hash) {
      window.scrollTo(0, 0)
    }
  }, [location.pathname, location.hash])

  return <>
    <a className="skip" href="#main">{text("main.prijedi_na_sadrzaj")}</a>
    <header className="site-header">
      <div className="container header-content">
        <Link to="/" className="brand">{text("main.atelje")}<span>.</span><small>{text("main.frizerski_salon")}</small></Link>
        <nav aria-label={text("main.glavna_navigacija")}>
          <Link to="/#usluge">{text("admin.usluge")}</Link>
          <NavLink to="/novosti">{text("main.novosti")}</NavLink>
          <NavLink to="/upravljanje">{text("booking.moja_rezervacija")}</NavLink>
          <NavLink to="/o-projektu">{text("main.o_projektu")}</NavLink>
          {session && <NavLink to="/profil">{text("main.moj_profil")}</NavLink>}
          {isAdmin && <NavLink to="/admin">{text("admin.administracija")}</NavLink>}
          {canEdit && <NavLink to="/cms">{text("main.cms")}</NavLink>}
        </nav>
        {session
          ? <button type="button" className="button secondary" onClick={logout}>{text("main.odjava")}</button>
          : <NavLink className="button secondary" to="/prijava">{text("auth.prijava")}</NavLink>}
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
        <Route path="/admin" element={isAdmin ? <AdminPage account={session.account} /> : <Restricted session={session} />} />
        <Route path="/cms" element={canEdit ? <CmsPage isAdmin={isAdmin} /> : <Restricted session={session} />} />
        <Route path="*" element={<div className="container page"><h1>{text("main.stranica_nije_pronadena")}</h1>
          <Link to="/">{text("main.povratak_na_pocetnu")}</Link></div>} />
      </Routes>
    </main>
    <footer className="site-footer">
      <div className="container footer-content">
        <Link to="/" className="brand">{text("main.atelje")}<span>.</span></Link>
        <span>{text("main.studentski_projekt_tvz_2026_2027")}</span>
      </div>
    </footer>
  </>
}

// Neprijavljenog korisnika šalje na prijavu, a prijavljenom javlja da nema pristup. Ovo samo skriva
// stranice u sučelju; prava zaštita su provjere ovlasti na poslužitelju.
function Restricted({ session }) {
  if (!session) return <Navigate to="/prijava" replace />
  return <div className="container page"><h1>{text("main.pristup_je_ogranicen")}</h1>
    <p>{text("main.ova_stranica_nije_dostupna_vasem_korisnickom_racunu")}</p><Link to="/">{text("main.povratak_na_pocetnu")}</Link>
  </div>
}

const root = createRoot(document.getElementById('root'))

// Pokretanje: prvo tekstovi sučelja (/api/site-text), zatim postojeća prijava (/api/auth/me), pa tek onda
// prvo iscrtavanje. Bez tekstova se prikazuje samo poruka da sadržaj nije dostupan.
async function start() {
  try {
    const texts = await api('/site-text')
    if (!texts?.['main.document_title']) throw new Error('Site text is unavailable')
    setSiteText(texts)
    document.title = text('main.document_title')
    // 401 only means nobody is signed in on this browser.
    const account = await api('/auth/me').catch(() => null)
    root.render(<BrowserRouter><App initialAccount={account} /></BrowserRouter>)
  } catch {
    root.render(<p role="alert">Sadržaj nije dostupan. Osvježite stranicu za ponovni pokušaj.</p>)
  }
}

start()

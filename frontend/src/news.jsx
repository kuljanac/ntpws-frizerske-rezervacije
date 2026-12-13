// Vijesti: javni popis s filtrima i straničenjem, detalj vijesti, izdvojene vijesti na početnoj stranici
// te CMS za urednike i administratore (vijesti, kategorije, objava, slike).
import { text } from './site-text.js'
import { useRef, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { api, withQuery } from './api.js'
import { useAction, useQuery } from './hooks.js'
import { formatDate, formatDateTime } from './time.js'
import { ArticleImageEditor, RichTextEditor } from './news-editor.jsx'
import { ConfirmButton, ErrorMessage, Field, Pagination, QueryFeedback } from './ui.jsx'

// Stanje filtara (pretraga, kategorija, status) i stranice; primjena novih filtara vraća na prvu stranicu.
function useFilters() {
  const [values, setValues] = useState({ q: '', categoryId: '', published: '' })
  const [page, setPage] = useState(0)
  function submit(event) {
    event.preventDefault()
    const form = new FormData(event.currentTarget)
    setValues({ q: form.get('q').trim(), categoryId: form.get('categoryId'), published: form.get('published') })
    setPage(0)
  }
  return { params: { ...values, page }, page, setPage, submit }
}

function NewsFilters({ filter, categories, cms }) {
  return <form className="panel form-grid filters" onSubmit={filter.submit}>
    <Field label={text("news.pretrazi_vijesti")}><input type="search" name="q" maxLength={120} /></Field>
    <Field label={text("news.kategorija")}><select name="categoryId">
      <option value="">{text("news.sve_kategorije")}</option>
      {categories.map((category) => <option key={category.id} value={category.id}>{category.name}</option>)}
    </select></Field>
    {cms && <Field label={text("news.status")}><select name="published">
      <option value="">{text("news.svi_statusi")}</option><option value="true">{text("news.objavljeno")}</option><option value="false">{text("news.nacrt")}</option>
    </select></Field>}
    <button className="button secondary">{text("news.primijeni_filtre")}</button>
  </form>
}

export function NewsPage() {
  const filter = useFilters()
  const categories = useQuery('/news/categories')
  const news = useQuery(withQuery('/news', filter.params))
  return <div className="container page stack">
    <h1>{text("main.novosti")}</h1>
    <NewsFilters filter={filter} categories={categories.data || []} />
    <ErrorMessage error={categories.error} />
    <QueryFeedback query={news} empty={news.data?.items.length === 0} emptyMessage={text("news.nema_vijesti_za_odabrane_filtre")} />
    <div className="cards">
      {news.data?.items.map((item) => <NewsCard key={item.id} item={item} />)}
    </div>
    <Pagination {...filter} hasMore={news.data?.hasMore} />
  </div>
}

export function NewsCard({ item }) {
  return <article className="panel news-card stack">
    {item.hasImage && <img className="news-thumb" src={'/api/news/' + item.id + '/image'} alt="" loading="lazy" />}
    <p className="eyebrow">{item.category.name} <span>· {formatDate(item.publishedAt)} · {item.author}</span></p>
    <h2><Link to={'/novosti/' + item.id}>{item.title}</Link></h2>
    <p>{item.summary}</p>
  </article>
}

export function LatestNews() {
  const news = useQuery('/news?size=3')
  return <section className="container section">
    <div className="section-heading">
      <h2>{text("news.iz_salona")}</h2>
      <Link to="/novosti">{text("news.procitajte_sve_novosti")}<span aria-hidden="true">↗</span></Link>
    </div>
    <QueryFeedback query={news} empty={news.data?.items.length === 0} emptyMessage={text("news.jos_nema_objavljenih_vijesti")} />
    <div className="cards">
      {news.data?.items.map((item) => <NewsCard key={item.id} item={item} />)}
    </div>
  </section>
}

// Detalj objavljene vijesti. bodyHtml se ubacuje kao HTML (dangerouslySetInnerHTML) jer ga je poslužitelj
// već očistio jsoupom (samo osnovne oznake bez atributa); starije vijesti bez HTML-a prikazuju običan tekst.
export function NewsArticle() {
  const { id } = useParams()
  const article = useQuery('/news/' + encodeURIComponent(id))
  return <div className="container page narrow stack">
    <Link to="/novosti">{text("news.sve_novosti")}</Link>
    <QueryFeedback query={article} />
    {article.data && <article className="stack article">
      <p className="eyebrow">{article.data.category.name}
        <span> · {formatDate(article.data.publishedAt)} · {article.data.author}</span></p>
      <h1>{article.data.title}</h1>
      <p className="intro">{article.data.summary}</p>
      {article.data.hasImage && <img className="article-image"
        src={'/api/news/' + article.data.id + '/image'} alt={article.data.imageAlt} />}
      {article.data.bodyHtml
        ? <div className="article-body formatted-article" dangerouslySetInnerHTML={{ __html: article.data.bodyHtml }} />
        : <div className="article-body">{article.data.body}</div>}
    </article>}
  </div>
}

// CMS stranica. Administrator ima kartice Vijesti i Kategorije, a urednik samo vijesti; koje vijesti
// urednik vidi (samo vlastite) određuje poslužitelj.
export function CmsPage({ isAdmin }) {
  const [tab, setTab] = useState('articles')
  const state = useCms()
  const categories = useQuery('/cms/categories', { revision: state.revision })
  return <div className="container page">
    <h1>{text("main.cms")}</h1>
    {isAdmin && <nav className="tab-bar" aria-label={text("news.uredivanje_sadrzaja")}>
      <button type="button" aria-pressed={tab === 'articles'} onClick={() => setTab('articles')}>{text("news.vijesti")}</button>
      <button type="button" aria-pressed={tab === 'categories'} onClick={() => setTab('categories')}>{text("news.kategorije")}</button>
    </nav>}
    <QueryFeedback query={categories} />
    {tab === 'articles' ? <ArticleEditor isAdmin={isAdmin} categories={categories.data || []} /> :
      <CategoryEditor categories={categories.data || []} state={state} />}
  </div>
}

// Zajednička kuka CMS-a: mutate() šalje izmjenu na /api/cms, nakon uspjeha poziva after(), povećava
// revision (popisi koji ga koriste dohvaćaju se ponovno) i prikazuje poruku o uspjehu.
function useCms() {
  const action = useAction()
  const [revision, setRevision] = useState(0)
  const [message, setMessage] = useState('')
  function mutate(path, method, body, success, after) {
    action.run(async () => {
      setMessage('')
      const result = await api('/cms' + path, { method, body })
      after?.(result)
      setRevision((value) => value + 1)
      setMessage(success)
    })
  }
  return { ...action, revision, message, mutate }
}

function Feedback({ state }) {
  return <>
    <ErrorMessage error={state.error} />
    {state.message && <p className="notice" role="status">{state.message}</p>}
  </>
}

// Dodavanje, preimenovanje i brisanje kategorija (samo administrator). Kategorija s vijestima ne može se
// obrisati: poslužitelj vraća 409 i poruka se prikazuje ispod obrasca.
function CategoryEditor({ categories, state }) {
  const [editing, setEditing] = useState(null)

  function submit(event) {
    event.preventDefault()
    const element = event.currentTarget
    const name = new FormData(element).get('name').trim()
    const path = editing ? '/categories/' + editing.id : '/categories'
    state.mutate(path, editing ? 'PUT' : 'POST', { name }, text("news.kategorija_je_spremljena"), () => {
      setEditing(null)
      element.reset()
    })
  }

  return <section className="stack">
    <h2>{text("news.kategorije")}</h2>
    <form className="panel stack" onSubmit={submit} key={editing?.id || 'new'}>
      <Field label={text("news.naziv_kategorije")}><input name="name" maxLength={100} required defaultValue={editing?.name} /></Field>
      <div className="actions">
        <button className="button" disabled={state.pending}>{editing ? text("news.spremi_kategoriju") : text("news.dodaj_kategoriju")}</button>
        {editing && <button type="button" className="button secondary" disabled={state.pending}
          onClick={() => setEditing(null)}>{text("admin.odustani")}</button>}
      </div>
    </form>
    <Feedback state={state} />
    <div className="record-list">
      {categories.map((category) => <div className="record" key={category.id}>
        <strong>{category.name}</strong>
        <div className="actions">
          <button type="button" className="button secondary small" disabled={state.pending}
            onClick={() => setEditing(category)}>{text("admin.uredi")}</button>
          <ConfirmButton className="button danger small" disabled={state.pending}
            question={text("news.obrisati_kategoriju")} detail={category.name}
            onConfirm={() => state.mutate('/categories/' + category.id, 'DELETE', undefined, text("news.kategorija_je_obrisana"), () => {
              if (editing?.id === category.id) setEditing(null)
            })}>{text("news.obrisi")}</ConfirmButton>
        </div>
      </div>)}
    </div>
  </section>
}

/**
 * Uređivanje vijesti u CMS-u: popis s filtrima, obrazac za novu ili postojeću vijest s uređivačem
 * obogaćenog teksta, uređivanje slike te, samo za administratora, objava, povlačenje i brisanje.
 * Šalje običan tekst (body) i HTML (bodyHtml) iz uređivača; poslužitelj HTML ponovno čisti.
 * selected je 'new' za novu vijest, ID vijesti koja se uređuje ili null kad obrazac nije otvoren.
 */
function ArticleEditor({ isAdmin, categories }) {
  const filter = useFilters()
  const state = useCms()
  const [selected, setSelected] = useState(null)
  const [imageId, setImageId] = useState(null)
  const [bodyError, setBodyError] = useState(null)
  const editor = useRef(null)
  const articles = useQuery(withQuery('/cms/articles', filter.params), { revision: state.revision })
  const detail = useQuery(typeof selected === 'number' ? '/cms/articles/' + selected : null, {
    revision: state.revision,
  })
  const image = useQuery(imageId ? '/cms/articles/' + imageId : null, { revision: state.revision })

  function save(event) {
    event.preventDefault()
    const form = new FormData(event.currentTarget)
    const body = editor.current.innerText.trim()
    const bodyHtml = editor.current.innerHTML
    if (!body || body.length > 20000 || bodyHtml.length > 20000) {
      setBodyError(new Error(text("news.unesite_tekst_vijesti_tekst_s_oblikovanjem_smije_imati")))
      editor.current.focus()
      return
    }
    setBodyError(null)
    const data = {
      categoryId: Number(form.get('categoryId')), title: form.get('title').trim(),
      summary: form.get('summary').trim(), body, bodyHtml,
    }
    const isNew = selected === 'new'
    state.mutate(isNew ? '/articles' : '/articles/' + selected, isNew ? 'POST' : 'PUT', data,
      isNew ? text("news.nacrt_je_spremljen") : text("news.vijest_je_spremljena"), () => {
        setSelected(null)
        filter.setPage(0)
      })
  }

  function edit(id) {
    setImageId(null)
    setBodyError(null)
    setSelected(id)
  }

  return <section className="stack">
    <div className="section-heading"><h2>{text("news.vijesti")}</h2>
      <button type="button" className="button" onClick={() => edit('new')}
        disabled={state.pending || !categories.length}>{text("news.nova_vijest")}</button></div>
    {!categories.length && <p className="muted">{text("news.dodajte_kategoriju_za_prvu_vijest")}</p>}
    <QueryFeedback query={detail} />
    {(selected === 'new' || detail.data) && <form className="panel stack" onSubmit={save} key={selected}>
      <h3>{selected === 'new' ? text("news.nova_vijest") : text("news.uredi_vijest")}</h3>
      <fieldset disabled={state.pending} className="stack">
        <Field label={text("news.naslov")}><input name="title" required maxLength={160} defaultValue={detail.data?.title} /></Field>
        <Field label={text("news.kategorija")}><select required name="categoryId" defaultValue={detail.data?.category.id || ''}>
          <option value="">{text("news.odaberite_kategoriju")}</option>
          {categories.map((category) => <option key={category.id} value={category.id}>{category.name}</option>)}
        </select></Field>
        <Field label={text("news.sazetak")}><textarea name="summary" required maxLength={400} defaultValue={detail.data?.summary} /></Field>
        <RichTextEditor article={detail.data} editor={editor} disabled={state.pending} />
        <ErrorMessage error={bodyError} />
      </fieldset>
      <div className="actions">
        <button className="button" disabled={state.pending}>
          {selected === 'new' ? text("news.spremi_nacrt") : text("news.spremi_vijest")}
        </button>
        <button type="button" className="button secondary" disabled={state.pending}
          onClick={() => setSelected(null)}>{text("admin.odustani")}</button>
      </div>
    </form>}
    <QueryFeedback query={image} />
    {image.data && <ArticleImageEditor key={imageId + '-' + state.revision} article={image.data}
      state={state} close={() => setImageId(null)} />}
    <Feedback state={state} />
    <NewsFilters filter={filter} categories={categories} cms />
    <QueryFeedback query={articles} empty={articles.data?.items.length === 0} />
    <div className="record-list">
      {articles.data?.items.map((item) => <div className="record" key={item.id}>
        <div>
          <strong>{item.title}</strong>
          <p className="muted">{item.category.name} · {item.publishedAt ? text("news.objavljeno") : text("news.nacrt")}</p>
          <p className="muted">{item.author}{text("news.izrada")}{formatDateTime(item.createdAt)}
            {text("news.izmjena")}{formatDateTime(item.updatedAt)}</p>
        </div>
        <div className="actions">
          <button type="button" className="button secondary small" disabled={state.pending}
            onClick={() => edit(item.id)}>{text("admin.uredi")}</button>
          <button type="button" className="button secondary small" disabled={state.pending} onClick={() => {
            setSelected(null)
            setImageId(item.id)
          }}>{text("news.slika")}</button>
          {isAdmin && <button type="button" className="button secondary small" disabled={state.pending} onClick={() => {
            state.mutate('/articles/' + item.id + '/publication', 'PUT', { published: !item.publishedAt },
              item.publishedAt ? text("news.vijest_je_vracena_u_nacrt") : text("news.vijest_je_objavljena"), () => setSelected(null))
          }}>{item.publishedAt ? text("news.vrati_u_nacrt") : text("news.objavi")}</button>}
          {isAdmin && <ConfirmButton className="button danger small" disabled={state.pending}
            question={text("news.obrisati_ovu_vijest")} detail={item.title}
            onConfirm={() => state.mutate('/articles/' + item.id, 'DELETE', undefined, text("news.vijest_je_obrisana"), () => {
              setSelected(null)
              setImageId(null)
            })}>{text("news.obrisi")}</ConfirmButton>}
        </div>
      </div>)}
    </div>
    <Pagination {...filter} hasMore={articles.data?.hasMore} />
  </section>
}

import { useRef, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { api, withQuery } from './api.js'
import { useAction, useQuery } from './hooks.js'
import { formatDate, formatDateTime } from './time.js'
import { ArticleImageEditor, RichTextEditor } from './news-editor.jsx'
import { ErrorMessage, Field, Pagination, QueryFeedback } from './ui.jsx'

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
    <Field label="Pretraži vijesti"><input type="search" name="q" maxLength={120} /></Field>
    <Field label="Kategorija"><select name="categoryId">
      <option value="">Sve kategorije</option>
      {categories.map((category) => <option key={category.id} value={category.id}>{category.name}</option>)}
    </select></Field>
    {cms && <Field label="Status"><select name="published">
      <option value="">Svi statusi</option><option value="true">Objavljeno</option><option value="false">Nacrt</option>
    </select></Field>}
    <button className="button secondary">Primijeni filtre</button>
  </form>
}

export function NewsPage() {
  const filter = useFilters()
  const categories = useQuery('/news/categories')
  const news = useQuery(withQuery('/news', filter.params))
  return <div className="container page stack">
    <h1>Novosti</h1>
    <NewsFilters filter={filter} categories={categories.data || []} />
    <ErrorMessage error={categories.error} />
    <QueryFeedback query={news} empty={news.data?.items.length === 0} emptyMessage="Nema vijesti za odabrane filtre." />
    <div className="cards">
      {news.data?.items.map((item) => <article className="panel news-card stack" key={item.id}>
        <p className="eyebrow">{item.category.name} <span>· {formatDate(item.publishedAt)} · {item.author}</span></p>
        <h2><Link to={'/novosti/' + item.id}>{item.title}</Link></h2>
        <p>{item.summary}</p>
      </article>)}
    </div>
    <Pagination {...filter} hasMore={news.data?.hasMore} />
  </div>
}

export function NewsArticle() {
  const { id } = useParams()
  const article = useQuery('/news/' + encodeURIComponent(id))
  return <div className="container page narrow stack">
    <Link to="/novosti">← Sve novosti</Link>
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

export function CmsPage({ auth, isAdmin }) {
  const [tab, setTab] = useState('articles')
  const state = useCms(auth)
  const categories = useQuery('/cms/categories', { auth, revision: state.revision })
  return <div className="container page">
    <h1>CMS</h1>
    {isAdmin && <nav className="tab-bar" aria-label="Uređivanje sadržaja">
      <button type="button" aria-pressed={tab === 'articles'} onClick={() => setTab('articles')}>Vijesti</button>
      <button type="button" aria-pressed={tab === 'categories'} onClick={() => setTab('categories')}>Kategorije</button>
    </nav>}
    <QueryFeedback query={categories} />
    {tab === 'articles' ? <ArticleEditor auth={auth} isAdmin={isAdmin} categories={categories.data || []} /> :
      <CategoryEditor categories={categories.data || []} state={state} />}
  </div>
}

function useCms(auth) {
  const action = useAction()
  const [revision, setRevision] = useState(0)
  const [message, setMessage] = useState('')
  function mutate(path, method, body, success, after) {
    action.run(async () => {
      setMessage('')
      const result = await api('/cms' + path, { method, body, auth })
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

function CategoryEditor({ categories, state }) {
  const [editing, setEditing] = useState(null)

  function submit(event) {
    event.preventDefault()
    const element = event.currentTarget
    const name = new FormData(element).get('name').trim()
    const path = editing ? '/categories/' + editing.id : '/categories'
    state.mutate(path, editing ? 'PUT' : 'POST', { name }, 'Kategorija je spremljena.', () => {
      setEditing(null)
      element.reset()
    })
  }

  return <section className="stack">
    <h2>Kategorije</h2>
    <form className="panel stack" onSubmit={submit} key={editing?.id || 'new'}>
      <Field label="Naziv kategorije"><input name="name" maxLength={100} required defaultValue={editing?.name} /></Field>
      <div className="actions">
        <button className="button" disabled={state.pending}>{editing ? 'Spremi kategoriju' : 'Dodaj kategoriju'}</button>
        {editing && <button type="button" className="button secondary" disabled={state.pending}
          onClick={() => setEditing(null)}>Odustani</button>}
      </div>
    </form>
    <Feedback state={state} />
    <div className="record-list">
      {categories.map((category) => <div className="record" key={category.id}>
        <strong>{category.name}</strong>
        <div className="actions">
          <button type="button" className="button secondary small" disabled={state.pending}
            onClick={() => setEditing(category)}>Uredi</button>
          <button type="button" className="button danger small" disabled={state.pending} onClick={() => {
            if (window.confirm('Obrisati kategoriju?')) {
              state.mutate('/categories/' + category.id, 'DELETE', undefined, 'Kategorija je obrisana.', () => {
                if (editing?.id === category.id) setEditing(null)
              })
            }
          }}>Obriši</button>
        </div>
      </div>)}
    </div>
  </section>
}

function ArticleEditor({ auth, isAdmin, categories }) {
  const filter = useFilters()
  const state = useCms(auth)
  const [selected, setSelected] = useState(null)
  const [imageId, setImageId] = useState(null)
  const [bodyError, setBodyError] = useState(null)
  const editor = useRef(null)
  const articles = useQuery(withQuery('/cms/articles', filter.params), { auth, revision: state.revision })
  const detail = useQuery(typeof selected === 'number' ? '/cms/articles/' + selected : null, {
    auth, revision: state.revision,
  })
  const image = useQuery(imageId ? '/cms/articles/' + imageId : null, { auth, revision: state.revision })

  function save(event) {
    event.preventDefault()
    const form = new FormData(event.currentTarget)
    const body = editor.current.innerText.trim()
    const bodyHtml = editor.current.innerHTML
    if (!body || body.length > 20000 || bodyHtml.length > 20000) {
      setBodyError(new Error('Unesite tekst vijesti. Tekst s oblikovanjem smije imati najviše 20 000 znakova.'))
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
      isNew ? 'Nacrt je spremljen.' : 'Vijest je spremljena.', () => {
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
    <div className="section-heading"><h2>Vijesti</h2>
      <button type="button" className="button" onClick={() => edit('new')}
        disabled={state.pending || !categories.length}>Nova vijest</button></div>
    {!categories.length && <p className="muted">Dodajte kategoriju za prvu vijest.</p>}
    <QueryFeedback query={detail} />
    {(selected === 'new' || detail.data) && <form className="panel stack" onSubmit={save} key={selected}>
      <h3>{selected === 'new' ? 'Nova vijest' : 'Uredi vijest'}</h3>
      <fieldset disabled={state.pending} className="stack">
        <Field label="Naslov"><input name="title" required maxLength={160} defaultValue={detail.data?.title} /></Field>
        <Field label="Kategorija"><select required name="categoryId" defaultValue={detail.data?.category.id || ''}>
          <option value="">Odaberite kategoriju</option>
          {categories.map((category) => <option key={category.id} value={category.id}>{category.name}</option>)}
        </select></Field>
        <Field label="Sažetak"><textarea name="summary" required maxLength={400} defaultValue={detail.data?.summary} /></Field>
        <RichTextEditor article={detail.data} editor={editor} disabled={state.pending} />
        <ErrorMessage error={bodyError} />
      </fieldset>
      <div className="actions">
        <button className="button" disabled={state.pending}>
          {selected === 'new' ? 'Spremi nacrt' : 'Spremi vijest'}
        </button>
        <button type="button" className="button secondary" disabled={state.pending}
          onClick={() => setSelected(null)}>Odustani</button>
      </div>
    </form>}
    <QueryFeedback query={image} />
    {image.data && <ArticleImageEditor key={imageId + '-' + state.revision} auth={auth} article={image.data}
      state={state} close={() => setImageId(null)} />}
    <Feedback state={state} />
    <NewsFilters filter={filter} categories={categories} cms />
    <QueryFeedback query={articles} empty={articles.data?.items.length === 0} />
    <div className="record-list">
      {articles.data?.items.map((item) => <div className="record" key={item.id}>
        <div>
          <strong>{item.title}</strong>
          <p className="muted">{item.category.name} · {item.publishedAt ? 'Objavljeno' : 'Nacrt'}</p>
          <p className="muted">{item.author} · Izrada {formatDateTime(item.createdAt)}
            {' · Izmjena '}{formatDateTime(item.updatedAt)}</p>
        </div>
        <div className="actions">
          <button type="button" className="button secondary small" disabled={state.pending}
            onClick={() => edit(item.id)}>Uredi</button>
          <button type="button" className="button secondary small" disabled={state.pending} onClick={() => {
            setSelected(null)
            setImageId(item.id)
          }}>Slika</button>
          {isAdmin && <button type="button" className="button secondary small" disabled={state.pending} onClick={() => {
            state.mutate('/articles/' + item.id + '/publication', 'PUT', { published: !item.publishedAt },
              item.publishedAt ? 'Vijest je vraćena u nacrt.' : 'Vijest je objavljena.', () => setSelected(null))
          }}>{item.publishedAt ? 'Vrati u nacrt' : 'Objavi'}</button>}
          {isAdmin && <button type="button" className="button danger small" disabled={state.pending} onClick={() => {
            if (window.confirm('Obrisati ovu vijest?')) {
                state.mutate('/articles/' + item.id, 'DELETE', undefined, 'Vijest je obrisana.', () => {
                  setSelected(null)
                  setImageId(null)
                })
            }
          }}>Obriši</button>}
        </div>
      </div>)}
    </div>
    <Pagination {...filter} hasMore={articles.data?.hasMore} />
  </section>
}

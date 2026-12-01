import { useEffect, useRef, useState } from 'react'
import { api } from './api.js'
import { ErrorMessage, Field, QueryFeedback } from './ui.jsx'

const formatting = [
  ['Podebljano', 'bold'], ['Kurziv', 'italic'],
  ['Popis', 'insertUnorderedList'], ['Numerirani popis', 'insertOrderedList'],
]

export function RichTextEditor({ article, editor, disabled }) {
  const initial = useRef(article)
  useEffect(() => {
    const node = editor.current
    // The CMS API returns only sanitized HTML in bodyHtml. Legacy body is plain text.
    if (initial.current?.bodyHtml) node.innerHTML = initial.current.bodyHtml
    else node.innerText = initial.current?.body ?? ''
  }, [editor])

  function format(command) {
    editor.current.focus()
    document.execCommand(command)
  }

  return <div className="field">
    <span id="article-body-label">Tekst vijesti</span>
    <div className="actions" role="group" aria-label="Oblikovanje teksta">
      {formatting.map(([label, command]) => <button key={command} type="button" className="button secondary small"
        onMouseDown={(event) => event.preventDefault()} onClick={() => format(command)}>{label}</button>)}
    </div>
    <div className="rich-editor" ref={editor} role="textbox" aria-labelledby="article-body-label"
      aria-multiline="true" aria-required="true" contentEditable={!disabled} suppressContentEditableWarning
      onPaste={(event) => {
        event.preventDefault()
        document.execCommand('insertText', false, event.clipboardData.getData('text/plain'))
      }} onDrop={(event) => event.preventDefault()} />
  </div>
}

function ImagePreview({ auth, id, alt }) {
  const [preview, setPreview] = useState({})
  useEffect(() => {
    const controller = new AbortController()
    let url
    api('/cms/articles/' + id + '/image', { auth, asImage: true, signal: controller.signal })
      .then((blob) => {
        if (controller.signal.aborted) return
        url = URL.createObjectURL(blob)
        setPreview({ url })
      })
      .catch((error) => { if (!controller.signal.aborted) setPreview({ error }) })
    return () => {
      controller.abort()
      if (url) URL.revokeObjectURL(url)
    }
  }, [auth, id])

  return preview.url ? <img className="article-image" src={preview.url} alt={alt} /> :
    <QueryFeedback query={{ loading: !preview.error, error: preview.error }} />
}

export function ArticleImageEditor({ auth, article, state, close }) {
  const path = '/articles/' + article.id + '/image'

  function upload(event) {
    event.preventDefault()
    state.mutate(path, 'PUT', new FormData(event.currentTarget), 'Slika je spremljena.')
  }

  return <section className="panel stack">
    <h3>Slika vijesti</h3>
    <p>{article.title}</p>
    {article.hasImage && <ImagePreview auth={auth} id={article.id} alt={article.imageAlt} />}
    <form className="stack" onSubmit={upload}>
      <Field label="JPEG ili PNG slika"><input type="file" name="file" accept="image/png,image/jpeg" required /></Field>
      <Field label="Opis slike"><input name="altText" maxLength={160} required defaultValue={article.imageAlt || ''} /></Field>
      <p className="muted">Najviše 2 MB i 8 megapiksela.</p>
      <div className="actions">
        <button className="button" disabled={state.pending}>{article.hasImage ? 'Zamijeni sliku' : 'Prenesi sliku'}</button>
        {article.hasImage && <button type="button" className="button danger" disabled={state.pending}
          onClick={() => {
            if (window.confirm('Ukloniti sliku s ove vijesti?')) {
              state.mutate(path, 'DELETE', undefined, 'Slika je uklonjena.')
            }
          }}>Ukloni sliku</button>}
        <button type="button" className="button secondary" onClick={close}>Zatvori</button>
      </div>
    </form>
  </section>
}

// CMS uređivač obogaćenog teksta za vijesti (contentEditable) i uređivanje slike vijesti
// (prijenos, zamjena i uklanjanje).
import { text } from './site-text.js'
import { useEffect, useRef, useState } from 'react'
import { api } from './api.js'
import { ConfirmButton, ErrorMessage, Field, QueryFeedback } from './ui.jsx'

const formatting = () => [
  [text("news-editor.podebljano"), 'bold'], [text("news-editor.kurziv"), 'italic'],
  [text("news-editor.popis"), 'insertUnorderedList'], [text("news-editor.numerirani_popis"), 'insertOrderedList'],
]

/**
 * Jednostavan uređivač obogaćenog teksta na contentEditable elementu. Gumbi koriste document.execCommand
 * (podebljano, kurziv, popisi), a onMouseDown s preventDefault čuva označeni tekst dok se klikne gumb.
 * Lijepljenje umeće samo običan tekst, a ispuštanje (drag and drop) je onemogućeno, pa u vijest ne ulazi
 * tuđe oblikovanje. Sadržaj pri spremanju čita ArticleEditor (news.jsx) preko ref-a editor.
 */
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
    <span id="article-body-label">{text("news-editor.tekst_vijesti")}</span>
    <div className="actions" role="group" aria-label={text("news-editor.oblikovanje_teksta")}>
      {formatting().map(([label, command]) => <button key={command} type="button" className="button secondary small"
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

// Pregled slike u CMS-u: dohvaća je funkcijom api() kao Blob i prikazuje preko privremenog object URL-a,
// koji se oslobađa (revokeObjectURL) kad se komponenta ukloni ili promijeni vijest.
function ImagePreview({ id, alt }) {
  const [preview, setPreview] = useState({})
  useEffect(() => {
    const controller = new AbortController()
    let url
    api('/cms/articles/' + id + '/image', { asImage: true, signal: controller.signal })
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
  }, [id])

  return preview.url ? <img className="article-image" src={preview.url} alt={alt} /> :
    <QueryFeedback query={{ loading: !preview.error, error: preview.error }} />
}

// Prijenos ili zamjena slike (multipart FormData s poljima file i altText) i uklanjanje uz potvrdu.
// Vrstu i veličinu slike konačno provjerava poslužitelj (NewsImage.read).
export function ArticleImageEditor({ article, state, close }) {
  const path = '/articles/' + article.id + '/image'

  function upload(event) {
    event.preventDefault()
    state.mutate(path, 'PUT', new FormData(event.currentTarget), text("news-editor.slika_je_spremljena"))
  }

  return <section className="panel stack">
    <h3>{text("news-editor.slika_vijesti")}</h3>
    <p>{article.title}</p>
    {article.hasImage && <ImagePreview id={article.id} alt={article.imageAlt} />}
    <form className="stack" onSubmit={upload}>
      <Field label={text("news-editor.jpeg_ili_png_slika")}><input type="file" name="file" accept="image/png,image/jpeg" required /></Field>
      <Field label={text("news-editor.opis_slike")}><input name="altText" maxLength={160} required defaultValue={article.imageAlt || ''} /></Field>
      <p className="muted">{text("news-editor.najvise_2_mb_i_8_megapiksela")}</p>
      <div className="actions">
        <button className="button" disabled={state.pending}>{article.hasImage ? text("news-editor.zamijeni_sliku") : text("news-editor.prenesi_sliku")}</button>
        {article.hasImage && <ConfirmButton className="button danger" disabled={state.pending}
          question={text("news-editor.ukloniti_sliku_s_ove_vijesti")} detail={article.title}
          onConfirm={() => state.mutate(path, 'DELETE', undefined, text("news-editor.slika_je_uklonjena"))}>
          {text("news-editor.ukloni_sliku")}</ConfirmButton>}
        <button type="button" className="button secondary" onClick={close}>{text("news-editor.zatvori")}</button>
      </div>
    </form>
  </section>
}

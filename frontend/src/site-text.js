// Tekstovi sučelja iz /api/site-text (tablica site_text). main.jsx ih sprema pri pokretanju
// (setSiteText), a text(ključ) vraća tekst ili sam ključ ako teksta nema.
// Objekt bez prototipa: ključ poput 'toString' ne može slučajno vratiti ugrađenu metodu.
let texts = Object.create(null)

export function setSiteText(values) {
  texts = Object.assign(Object.create(null), values)
}

export function text(key) {
  return texts[key] ?? key
}

let texts = Object.create(null)

export function setSiteText(values) {
  texts = Object.assign(Object.create(null), values)
}

export function text(key) {
  return texts[key] ?? key
}

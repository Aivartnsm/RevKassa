// Copies text for the member to paste into their bank's transfer form. The Clipboard API needs a secure page
// (https or localhost); elsewhere the old copy command is the fallback. Resolves true when copied.
export function copyText(text) {
  if (navigator.clipboard && window.isSecureContext) {
    return navigator.clipboard.writeText(text).then(() => true).catch(() => copyWithSelection(text))
  }
  return Promise.resolve(copyWithSelection(text))
}

function copyWithSelection(text) {
  const field = document.createElement('textarea')
  field.value = text
  field.setAttribute('readonly', '')
  field.style.position = 'fixed'
  field.style.opacity = '0'
  document.body.appendChild(field)
  field.select()
  let copied = false
  try {
    copied = document.execCommand('copy')
  } catch {
    copied = false
  }
  document.body.removeChild(field)
  return copied
}

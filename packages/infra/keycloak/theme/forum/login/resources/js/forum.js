// The login form submits only with both fields filled; each empty one gets its own message (as the prototype).
document.addEventListener('DOMContentLoaded', () => {
  const form = document.getElementById('kc-form-login')
  if (form) setUp(form)
})

function setUp(form) {
  const fields = [
    { id: 'username', message: form.dataset.missingUsername, blank: (v) => !v.trim() },
    { id: 'password', message: form.dataset.missingPassword, blank: (v) => !v },
  ]

  const clear = (input) => {
    input.removeAttribute('aria-invalid')
    input.closest('.pf-v5-c-form__group')?.querySelector('.forum-field-error')?.remove()
  }

  for (const { id } of fields) {
    document.getElementById(id)?.addEventListener('input', (event) => clear(event.target))
  }

  form.addEventListener('submit', (event) => {
    let missing = false
    for (const { id, message, blank } of fields) {
      const input = document.getElementById(id)
      if (!input) continue
      clear(input)
      if (blank(input.value)) {
        missing = true
        input.setAttribute('aria-invalid', 'true')
        const error = document.createElement('p')
        error.className = 'forum-field-error'
        error.setAttribute('role', 'alert')
        error.textContent = message
        input.closest('.pf-v5-c-form__group')?.append(error)
      }
    }
    if (missing) {
      event.preventDefault()
      return
    }
    form.login.disabled = true
  })
}

// The theme button of the prototype: the page follows the system until it is used, then keeps the choice.
const THEME_KEY = 'forum.theme'
const DARK_CLASS = 'pf-v5-theme-dark'
const MOON =
  '<svg width="20" height="20" viewBox="0 0 24 24" fill="currentColor" stroke="currentColor" stroke-width="2" aria-hidden="true"><path d="M20 14.5A8.5 8.5 0 0 1 9.5 4 8.5 8.5 0 1 0 20 14.5z"/></svg>'
const SUN =
  '<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="square" aria-hidden="true"><circle cx="12" cy="12" r="4"/><path d="M12 2v3M12 19v3M2 12h3M19 12h3M4.9 4.9l2.1 2.1M17 17l2.1 2.1M4.9 19.1L7 17M17 7l2.1-2.1"/></svg>'

function savedTheme() {
  try {
    return localStorage.getItem(THEME_KEY)
  } catch {
    return null
  }
}

function applyTheme(dark, button) {
  document.documentElement.classList.toggle(DARK_CLASS, dark)
  if (button) button.innerHTML = dark ? SUN : MOON
}

document.addEventListener('DOMContentLoaded', () => {
  const form = document.getElementById('kc-form-login')
  const username = document.getElementById('username')
  if (form && username && form.dataset.usernamePlaceholder) {
    username.placeholder = form.dataset.usernamePlaceholder
  }

  const button = document.createElement('button')
  button.type = 'button'
  button.className = 'forum-theme-toggle'
  button.setAttribute('aria-label', form?.dataset.themeLabel || 'Alternar tema claro e escuro')
  const choice = savedTheme()
  const dark = choice ? choice === 'dark' : window.matchMedia('(prefers-color-scheme: dark)').matches
  applyTheme(dark, button)
  button.addEventListener('click', () => {
    const next = !document.documentElement.classList.contains(DARK_CLASS)
    try {
      localStorage.setItem(THEME_KEY, next ? 'dark' : 'light')
    } catch {}
    applyTheme(next, button)
  })
  document.body.append(button)
})

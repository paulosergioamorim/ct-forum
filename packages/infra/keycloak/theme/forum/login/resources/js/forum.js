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

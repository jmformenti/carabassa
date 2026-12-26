import { vi } from 'vitest'

// The simulated browser measures nothing: here the items are in rows of 6, each row 400 px high.
// While something is open over the page, Vuetify fixes it: the document is then as high as the window.
export const giveHeightToTheItems = () => {
  const page = document.documentElement
  const height = () => Math.ceil(document.querySelectorAll('.v-col[title]').length / 6) * 400
  const isFixed = () => !!document.querySelector('.v-overlay--active')
  page.scrollTop = 0
  vi.spyOn(page, 'offsetHeight', 'get').mockImplementation(() => isFixed() ? window.innerHeight : height())
  vi.spyOn(document.body, 'getBoundingClientRect')
    .mockImplementation(() => new DOMRect(0, -page.scrollTop, window.innerWidth, height()))
}

export const scrollToTheEnd = () => {
  document.documentElement.scrollTop = document.documentElement.offsetHeight - window.innerHeight
  window.dispatchEvent(new Event('scroll'))
}

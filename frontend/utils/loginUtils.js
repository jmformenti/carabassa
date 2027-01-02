// The login page. After the login, it goes on to the page that the visitor wanted.
export const getLoginPath = (wantedPath) =>
  wantedPath === '/' ? '/login' : `/login?redirect=${encodeURIComponent(wantedPath)}`

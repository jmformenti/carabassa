import { $fetch } from 'ofetch'
import { useRuntimeConfig } from '#imports'
import { getLoginPath } from '~/utils/loginUtils'

export class CarabassaService {
  constructor(datasetStore, authStore) {
    const runtimeConfig = useRuntimeConfig()
    this.apiBaseURL = runtimeConfig.public.apiBaseUrl || ''
    this.datasetStore = datasetStore
    this.authStore = authStore
    this.tagInfosCache = null
    this.tagInfosCachePromise = null
    const fetch = $fetch.create({
      onResponseError: ({ response }) => {
        if (response && response.status === 401) {
          this._handleUnauthorized()
        }
      }
    })
    this.fetch = async (url, options) => {
      try {
        return await fetch(url, options)
      } catch (err) {
        // The pages show the reason that the server gives or, without one, the code
        if (err.status) err.message = err.data?.message || `Error ${err.status} ${err.statusText}`.trim()
        throw err
      }
    }
  }

  _handleUnauthorized() {
    if (this.authStore) {
      this.authStore.logout()
    }
    // another request may have already opened it
    if (typeof window !== 'undefined' && window.location.pathname !== '/login') {
      window.location.replace(getLoginPath(window.location.pathname + window.location.search))
    }
  }

  _headers() {
    return this.authStore ? this.authStore.authHeaders : {}
  }

  getDatasetByName(datasetName) {
    return this.fetch(
      `${this.apiBaseURL}/api/dataset/name/${datasetName}`,
      { headers: this._headers() }
    ).then((data) => {
      return Promise.resolve(data)
    })
  }

  async _fetchAllPages(path, listName) {
    const elements = []
    for (let page = 0, totalPages = 1; page < totalPages; page++) {
      const data = await this.fetch(
        `${this.apiBaseURL}${path}`,
        { headers: this._headers(), query: { page, size: 100 } }
      )
      elements.push(...(data.content ?? data._embedded?.[listName] ?? []))
      totalPages = data.page?.totalPages ?? 1
    }
    return elements
  }

  getDatasets() {
    return this._fetchAllPages('/api/dataset', 'datasetEntityRepresentationList')
  }

  askItems(question) {
    const datasetId = this.datasetStore?.dataset?.id
    if (!datasetId) {
      return Promise.reject(new Error('No dataset selected.'))
    }
    return this.fetch(
      `${this.apiBaseURL}/api/dataset/${datasetId}/ask`,
      {
        method: 'POST',
        headers: this._headers(),
        body: { question }
      }
    )
  }

  getItems(currentPage, pageSize, searchString, sort) {
    const query = {
      size: pageSize,
      page: currentPage
    }
    if (searchString) {
      query.search = searchString
    }
    if (sort) {
      query.sort = sort
    }
    return this.fetch(
      `${this.apiBaseURL}/api/dataset/${this.datasetStore.dataset.id}/item`,
      {
        headers: this._headers(),
        query: query
      }
    )
  }

  getFavorites(currentPage, pageSize, sort) {
    const query = {
      size: pageSize,
      page: currentPage
    }
    if (sort) {
      query.sort = sort
    }
    return this.fetch(
      `${this.apiBaseURL}/api/user/favorite`,
      {
        headers: this._headers(),
        query: query
      }
    )
  }

  getTagInfos(page = 0, size = 200, { forceRefresh = false } = {}) {
    if (!forceRefresh && Array.isArray(this.tagInfosCache)) {
      return Promise.resolve(this.tagInfosCache)
    }

    if (!forceRefresh && this.tagInfosCachePromise) {
      return this.tagInfosCachePromise
    }

    this.tagInfosCachePromise = this.fetch(
      `${this.apiBaseURL}/api/tag-info?page=${page}&size=${size}`,
      { headers: this._headers() }
    ).then((data) => {
      let tagInfos = []
      if (data && data._embedded) {
        tagInfos = data._embedded.tagInfoEntityRepresentationList || []
      }
      this.tagInfosCache = tagInfos
      return tagInfos
    }).finally(() => {
      this.tagInfosCachePromise = null
    })

    return this.tagInfosCachePromise
  }

  getPublicTagInfos(page = 0, size = 200, options = {}) {
    return this.getTagInfos(page, size, options).then((tagInfos) =>
      tagInfos.filter((tagInfo) => !tagInfo.internal)
    )
  }

  getItem(item) {
    return this.fetch(
      `${this.apiBaseURL}/api/dataset/${item.datasetId}/item/${item.id}`,
      { headers: this._headers() }
    )
  }

  async itemExists(hash) {
    try {
      await this.fetch(
        `${this.apiBaseURL}/api/dataset/${this.datasetStore.dataset.id}/item/exists/${hash}`,
        { headers: this._headers() }
      )
      return true
    } catch (err) {
      if (err.response?.status === 404) return false
      throw err
    }
  }

  addItemTag(item, tagRepresentation) {
    return this.fetch(
      `${this.apiBaseURL}/api/dataset/${item.datasetId}/item/${item.id}/tag`,
      {
        method: 'POST',
        headers: this._headers(),
        body: tagRepresentation
      }
    )
  }

  getItemThumbnailURL(item) {
    const url = `${this.apiBaseURL}/api/dataset/${item.datasetId}/item/${item.id}/thumbnail`
    if (this.authStore && this.authStore.token) {
      return `${url}?token=${this.authStore.token}`
    }
    return url
  }

  getItemContentURL(item) {
    const url = `${this.apiBaseURL}/api/dataset/${item.datasetId}/item/${item.id}/content`
    if (this.authStore && this.authStore.token) {
      return `${url}?token=${this.authStore.token}`
    }
    return url
  }

  deleteItem(item) {
    return this.fetch(
      `${this.apiBaseURL}/api/dataset/${item.datasetId}/item/${item.id}`,
      { method: 'DELETE', headers: this._headers() }
    )
  }

  deleteItemTag(item, tagId) {
    return this.fetch(
      `${this.apiBaseURL}/api/dataset/${item.datasetId}/item/${item.id}/tag/${tagId}`,
      { method: 'DELETE', headers: this._headers() }
    )
  }

  async addItem(file) {
    const formData = new FormData()
    formData.append('file', file, file.name)
    try {
      return await this.fetch(
        `${this.apiBaseURL}/api/dataset/${this.datasetStore.dataset.id}/item`,
        { method: 'POST', headers: this._headers(), body: formData }
      )
    } catch (err) {
      if (err.response?.status === 409) {
        const duplicate = new Error('Duplicate')
        duplicate.isDuplicate = true
        throw duplicate
      }
      throw err
    }
  }

  async getItemTagValues(tagName) {
    const path = `/api/dataset/${this.datasetStore.dataset.id}/item/tag/${tagName}/values`
    const values = await this._fetchAllPages(path, 'stringList')
    return values.sort((a, b) => String(a || '').localeCompare(String(b || ''), undefined, { sensitivity: 'base' }))
  }

  changeMyDefaultDataset(defaultDataset) {
    return this.fetch(
      `${this.apiBaseURL}/api/auth/me/default-dataset`,
      {
        method: 'PUT',
        headers: this._headers(),
        body: { defaultDataset }
      }
    )
  }

  refreshToken() {
    return this.fetch(
      `${this.apiBaseURL}/api/auth/refresh`,
      {
        method: 'POST',
        headers: this._headers()
      }
    )
  }

  // -------------------------------------------------------------------------
  // User Management (Admin only)
  // -------------------------------------------------------------------------

  getUsers() {
    return this.fetch(
      `${this.apiBaseURL}/api/auth/users`,
      { headers: this._headers() }
    )
  }

  createUser(user) {
    return this.fetch(
      `${this.apiBaseURL}/api/auth/users`,
      {
        method: 'POST',
        headers: this._headers(),
        body: user
      }
    )
  }

  updateUser(id, user) {
    return this.fetch(
      `${this.apiBaseURL}/api/auth/users/${id}`,
      {
        method: 'PUT',
        headers: this._headers(),
        body: user
      }
    )
  }

  deleteUser(id) {
    return this.fetch(
      `${this.apiBaseURL}/api/auth/users/${id}`,
      {
        method: 'DELETE',
        headers: this._headers()
      }
    )
  }

  changeMyPassword(password) {
    return this.fetch(
      `${this.apiBaseURL}/api/auth/me/password`,
      {
        method: 'PUT',
        headers: this._headers(),
        body: { password }
      }
    )
  }

  getMyTokens() {
    return this.fetch(
      `${this.apiBaseURL}/api/auth/me/tokens`,
      { headers: this._headers() }
    )
  }

  createMyToken(token) {
    return this.fetch(
      `${this.apiBaseURL}/api/auth/me/tokens`,
      {
        method: 'POST',
        headers: this._headers(),
        body: token
      }
    )
  }

  revokeMyToken(id) {
    return this.fetch(
      `${this.apiBaseURL}/api/auth/me/tokens/${id}`,
      {
        method: 'DELETE',
        headers: this._headers()
      }
    )
  }
}

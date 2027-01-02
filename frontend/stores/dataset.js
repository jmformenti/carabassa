import { defineStore } from 'pinia'

export const useDatasetStore = defineStore('dataset', {
  state: () => ({
    dataset: null,
    datasetsLoaded: false,
    // The last list, to show it again when the user comes back to it
    listState: {
      datasetName: null,
      items: [],
      totalItems: 0,
      searchString: '',
      sort: null,
      scrollPosition: 0,
      searched: false
    }
  }),
  actions: {
    setListState(state) {
      this.listState = { ...this.listState, ...state };
    },
    removeListItem(id) {
      const items = this.listState.items.filter(item => item.id !== id)
      const totalItems = this.listState.totalItems - (this.listState.items.length - items.length)
      this.setListState({ items, totalItems })
    },
    // The list of favorites has to be loaded again: now it has one more, or one less
    setListItemFavorite(id, favorite) {
      if (this.listState.isFavorites) this.setListState({ items: [] })
      const item = this.listState.items.find(item => item.id === id)
      if (item) {
        item.favorite = favorite
        // The tags may have changed elsewhere: toggleFavorite loads them again when it needs them
        delete item.tags
      }
    }
  }
});

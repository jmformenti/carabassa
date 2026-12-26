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
    }
  }
});

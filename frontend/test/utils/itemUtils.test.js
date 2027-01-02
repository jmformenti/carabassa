import { describe, it, expect } from 'vitest'
import {
  isVideo, formatSize, parseTagValue, formatDate, getDatasetPath, getItemPath, buildTagSearch
} from '~/utils/itemUtils'

describe('itemUtils', () => {
  describe('isVideo', () => {
    it('is true for a video, whatever the case', () => {
      expect(isVideo({ type: 'video' })).toBeTruthy()
      expect(isVideo({ type: 'VIDEO' })).toBeTruthy()
      expect(isVideo({ type: 'Video' })).toBeTruthy()
    })

    it('is false for an image or no item', () => {
      expect(isVideo({ type: 'IMAGE' })).toBeFalsy()
      expect(isVideo(null)).toBeFalsy()
      expect(isVideo(undefined)).toBeFalsy()
    })
  })

  describe('formatSize', () => {
    it('shows bytes, kilobytes and megabytes', () => {
      expect(formatSize(0)).toBe('0 Bytes')
      expect(formatSize(1024)).toBe('1 KB')
      expect(formatSize(1536)).toBe('1.5 KB')
      expect(formatSize(1048576)).toBe('1 MB')
    })
  })

  describe('paths of the pages', () => {
    it('encode the name of the dataset', () => {
      expect(getDatasetPath('summer 2019')).toBe('/dataset/summer%202019')
      expect(getItemPath({ datasetName: 'what? #1', id: 7 })).toBe('/dataset/what%3F%20%231/item/7')
    })
  })

  describe('parseTagValue', () => {
    it('is empty for null and undefined', () => {
      expect(parseTagValue(null)).toBe('')
      expect(parseTagValue(undefined)).toBe('')
    })

    it('shows text, booleans and small numbers as text', () => {
      expect(parseTagValue('beach')).toBe('beach')
      expect(parseTagValue(true)).toBe('true')
      expect(parseTagValue(false)).toBe('false')
      expect(parseTagValue(42)).toBe('42')
    })

    it('shows a date at midnight UTC as YYYY-MM-DD, given as text', () => {
      expect(parseTagValue('2019-07-07T00:00:00Z')).toBe('2019-07-07')
      expect(parseTagValue('2019-07-07')).toBe('2019-07-07')
    })

    it('shows a date at midnight UTC as YYYY-MM-DD, given as a number', () => {
      // 2019-07-07T00:00:00Z in epoch milliseconds
      expect(parseTagValue(1562457600000)).toBe('2019-07-07')
    })
  })

  describe('formatDate', () => {
    it('is empty without a date', () => {
      expect(formatDate(null)).toBe('')
      expect(formatDate('')).toBe('')
    })

    it('contains the year', () => {
      expect(formatDate('2019-07-07T12:00:00Z')).toContain('2019')
    })
  })

  describe('buildTagSearch', () => {
    it('is the name and the value, without quotes when they need none', () => {
      expect(buildTagSearch('place', 'Barcelona')).toBe('place:Barcelona')
    })

    it('quotes the name and the value that contain spaces', () => {
      expect(buildTagSearch('race name', 'Cursa de les Aixetes')).toBe('"race name":"Cursa de les Aixetes"')
      expect(buildTagSearch('race', 'Cursa de les Aixetes')).toBe('race:"Cursa de les Aixetes"')
    })

    it('quotes a value that contains a search operator', () => {
      expect(buildTagSearch('time', '10:30')).toBe('time:"10:30"')
      expect(buildTagSearch('score', 'a<b')).toBe('score:"a<b"')
      expect(buildTagSearch('score', 'a>b')).toBe('score:"a>b"')
      expect(buildTagSearch('score', 'a=b')).toBe('score:"a=b"')
    })

    it('escapes the quotes and the backslashes of what it quotes', () => {
      expect(buildTagSearch('place', 'the "old" town')).toBe('place:"the \\"old\\" town"')
      expect(buildTagSearch('place', 'it"s')).toBe('place:"it\\"s"')
      expect(buildTagSearch('folder', 'C:\\photos')).toBe('folder:"C:\\\\photos"')
      expect(buildTagSearch('the "old" name', 'x')).toBe('"the \\"old\\" name":x')
    })

    it('leaves a backslash as it is when it quotes nothing', () => {
      expect(buildTagSearch('folder', 'summer\\2019')).toBe('folder:summer\\2019')
    })

    it('searches a date by its day', () => {
      expect(buildTagSearch('day', '2025-04-06T00:00:00Z')).toBe('day:2025-04-06')
    })

    it('is only the name when there is no value', () => {
      expect(buildTagSearch('holidays', null)).toBe('holidays')
      expect(buildTagSearch('holidays', undefined)).toBe('holidays')
      expect(buildTagSearch('holidays', '')).toBe('holidays')
      expect(buildTagSearch('summer holidays', null)).toBe('"summer holidays"')
    })

    it('keeps numbers and booleans as they are', () => {
      expect(buildTagSearch('km', 42)).toBe('km:42')
      expect(buildTagSearch('public', true)).toBe('public:true')
    })
  })
})

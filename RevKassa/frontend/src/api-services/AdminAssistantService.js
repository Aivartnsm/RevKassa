import axios from 'axios'

export default {
  // { enabled }: off when the server has no Gemini key; the panel is then not shown at all
  getStatus() {
    return axios.get('/api/admin/assistant/status')
  },
  // kind: BUDGET, QUANTITIES, RECIPE or QUESTION → { answer, suggestedLines, structured, remainingToday }
  ask(eventId, kind, question) {
    return axios.post('/api/admin/events/' + eventId + '/assistant', { kind: kind, question: question || null })
  }
}

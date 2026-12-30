// The register name when the reader may see it: the treasurer's lists go by it
export function pickerName(member) {
  return (member.treasurer && member.treasurer.registerName) || member.displayName
}

export function byPickerName(first, second) {
  return pickerName(first).localeCompare(pickerName(second), 'et')
}

// The best matches for a typed name: a name starting with it before one that only contains it
export function matchingMembers(members, text, excludedIds, limit) {
  const searched = text.trim().toLowerCase()
  if (searched === '') {
    return []
  }
  const namesOf = member => [pickerName(member), member.displayName].map(name => name.toLowerCase())
  const startsWith = member => namesOf(member).some(name => name.startsWith(searched))
  return members
    .filter(member => !excludedIds.includes(member.memberId) && namesOf(member).some(name => name.includes(searched)))
    .sort((first, second) => startsWith(second) - startsWith(first) || byPickerName(first, second))
    .slice(0, limit)
}

// { levelId, levelName, memberIds }: who a whole level adds in this city. Resigned and deceased members are left out,
// inactive ones not (as with the membership fee)
export function levelGroups(members, cityId) {
  const groups = new Map()
  members.filter(member => member.homeCityId === cityId && !member.former).forEach(member => {
    if (!groups.has(member.levelId)) {
      groups.set(member.levelId, { levelId: member.levelId, levelName: member.levelName, memberIds: [] })
    }
    groups.get(member.levelId).memberIds.push(member.memberId)
  })
  return [...groups.values()].sort((first, second) => first.levelName.localeCompare(second.levelName, 'et'))
}

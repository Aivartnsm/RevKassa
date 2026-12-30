import { describe, expect, it } from 'vitest'
import { levelGroups, matchingMembers } from './memberPicker'

const member = (memberId, displayName, more = {}) =>
  ({ memberId, displayName, levelId: 6, levelName: 'ksv!', homeCityId: 1, former: false, active: true, treasurer: null, ...more })

describe('matchingMembers', () => {
  const karl = member(1, 'Karl', { treasurer: { registerName: 'Kuusk, Karl' } })
  const askur = member(2, 'Askur')
  const kusti = member(3, 'Kusti')

  it('namesStartingWithTheTextComeFirst', () => {
    expect(matchingMembers([askur, kusti, karl], 'KU', [], 5)).toEqual([kusti, karl, askur])
  })

  it('bothNamesAreSearched_chosenOnesLeftOut', () => {
    expect(matchingMembers([karl, kusti], 'karl', [], 5)).toEqual([karl])
    expect(matchingMembers([karl, kusti], 'k', [1], 5)).toEqual([kusti])
  })

  it('emptyText_findsNobody_andTheLimitHolds', () => {
    expect(matchingMembers([karl], ' ', [], 5)).toEqual([])
    expect(matchingMembers([karl, kusti], 'k', [], 1)).toHaveLength(1)
  })
})

describe('levelGroups', () => {
  it('formerAndOtherCitysMembersAreLeftOut_inactiveOnesNot', () => {
    const members = [member(1, 'A'), member(2, 'B', { former: true }), member(3, 'C', { homeCityId: 2 }), member(4, 'D', { active: false }),
      member(5, 'E', { levelId: 7, levelName: 'b!vil!' })]

    expect(levelGroups(members, 1)).toEqual([
      { levelId: 7, levelName: 'b!vil!', memberIds: [5] },
      { levelId: 6, levelName: 'ksv!', memberIds: [1, 4] }
    ])
  })
})

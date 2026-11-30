import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import PreauthStatusBadge from './PreauthStatusBadge.vue'

describe('PreauthStatusBadge', () => {
  it('marks auto-approval with its own label and an outline', () => {
    const badge = mount(PreauthStatusBadge, {
      props: { request: { status: 'APPROVED', autoApproved: true } },
    })

    expect(badge.text()).toBe('Auto-approved')
    expect(badge.classes()).toContain('badge--outline')
  })

  it('shows a reviewer approval as a solid Approved badge', () => {
    const badge = mount(PreauthStatusBadge, {
      props: { request: { status: 'APPROVED', autoApproved: false } },
    })

    expect(badge.text()).toBe('Approved')
    expect(badge.classes()).toEqual(expect.arrayContaining(['badge--success']))
    expect(badge.classes()).not.toContain('badge--outline')
  })

  it.each([
    ['PENDING', 'Pending', 'badge--warning'],
    ['DECLINED', 'Declined', 'badge--danger'],
  ] as const)('shows %s as %s', (status, label, tone) => {
    const badge = mount(PreauthStatusBadge, { props: { request: { status, autoApproved: false } } })

    expect(badge.text()).toBe(label)
    expect(badge.classes()).toContain(tone)
  })
})

<script setup lang="ts">
import { computed } from 'vue'
import { RouterLink, useRoute } from 'vue-router'
import { listPreauthRequests, PREAUTH_STATUSES, type PreauthStatus } from '@/api/preauth'
import { useApiQuery } from '@/composables/useApiQuery'
import AsyncState from '@/components/AsyncState.vue'
import PreauthStatusBadge from '@/components/PreauthStatusBadge.vue'
import { formatDateTime, formatKes } from '@/utils/format'

const route = useRoute()

const status = computed<PreauthStatus | undefined>(() =>
  PREAUTH_STATUSES.find((s) => s === route.query.status),
)

const filters = [
  { label: 'All', value: undefined },
  { label: 'Pending', value: 'PENDING' },
  { label: 'Approved', value: 'APPROVED' },
  { label: 'Declined', value: 'DECLINED' },
] as const

const { data, error, loading, reload } = useApiQuery(
  (signal) => listPreauthRequests(status.value, signal),
  status,
)

const requests = computed(() => data.value ?? [])
const emptyText = computed(() =>
  status.value ? `No ${status.value.toLowerCase()} requests.` : 'No requests yet.',
)
</script>

<template>
  <div class="stack">
    <div class="page-head">
      <h1>Pre-authorization requests</h1>
      <RouterLink :to="{ name: 'preauth-new' }" class="button">New request</RouterLink>
    </div>

    <ul class="filter" aria-label="Filter by status">
      <li v-for="filter in filters" :key="filter.label">
        <RouterLink
          :to="{ query: filter.value ? { status: filter.value } : {} }"
          :aria-current="filter.value === status ? 'true' : 'false'"
        >
          {{ filter.label }}
        </RouterLink>
      </li>
    </ul>

    <div class="card table-card">
      <AsyncState
        :loading="loading"
        :error="error"
        :empty="requests.length === 0"
        :empty-text="emptyText"
        @retry="reload"
      >
        <div class="table-wrap">
          <table>
            <thead>
              <tr>
                <th>Reference</th>
                <th>Member</th>
                <th>Hospital</th>
                <th>Procedure</th>
                <th class="num">Estimated cost</th>
                <th>Status</th>
                <th>Submitted</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="request in requests" :key="request.id">
                <td>
                  <RouterLink
                    class="ref"
                    :to="{ name: 'preauth-detail', params: { id: request.id } }"
                  >
                    {{ request.hospitalPreauthReference }}
                  </RouterLink>
                </td>
                <td>{{ request.memberNumber }}</td>
                <td>{{ request.hospitalName }}</td>
                <td>{{ request.procedure }}</td>
                <td class="num">{{ formatKes(request.estimatedCost) }}</td>
                <td><PreauthStatusBadge :request="request" /></td>
                <td class="muted">{{ formatDateTime(request.createdAt) }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </AsyncState>
    </div>
  </div>
</template>

<style scoped>
.page-head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 0.75rem;
}

h1 {
  font-size: 1.4rem;
}

.filter {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem;
  padding: 0;
  list-style: none;
}

.filter a {
  display: inline-block;
  padding: 0.35rem 0.85rem;
  border: 1px solid var(--color-border);
  border-radius: 999px;
  background: var(--color-surface);
  color: var(--color-text);
  font-size: 0.9rem;
  text-decoration: none;
}

.filter a[aria-current='true'] {
  border-color: var(--color-primary);
  background: var(--color-primary);
  color: #fff;
  font-weight: 600;
}

.table-card {
  padding: 0;
}

th {
  font-size: 0.8rem;
  color: var(--color-muted);
  text-transform: uppercase;
  letter-spacing: 0.04em;
}

tbody tr:last-child td {
  border-bottom: none;
}

tbody tr:hover,
tbody tr:hover td:first-child {
  background: var(--color-background);
}

/* Keeps the reference (the row's link) visible while the table scrolls sideways. */
th:first-child,
td:first-child {
  position: sticky;
  left: 0;
  z-index: 1;
  background: var(--color-surface);
  box-shadow: inset -1px 0 0 var(--color-border);
}

.num {
  text-align: right;
  font-variant-numeric: tabular-nums;
}

.ref {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 0.9rem;
}
</style>

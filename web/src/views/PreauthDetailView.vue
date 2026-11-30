<script setup lang="ts">
import { computed, ref } from 'vue'
import { RouterLink, useRoute } from 'vue-router'
import { ApiError, describeError } from '@/api/http'
import {
  approvePreauthRequest,
  declinePreauthRequest,
  getPreauthRequest,
  type PreauthRequest,
} from '@/api/preauth'
import { useApiQuery } from '@/composables/useApiQuery'
import AsyncState from '@/components/AsyncState.vue'
import FormField from '@/components/FormField.vue'
import PreauthStatusBadge from '@/components/PreauthStatusBadge.vue'
import { formatDateTime, formatKes } from '@/utils/format'

const route = useRoute()
const id = computed(() => Number(route.params.id))

const { data, error, loading, reload } = useApiQuery(
  (signal) => getPreauthRequest(id.value, signal),
  id,
)

const notFound = computed(() => error.value instanceof ApiError && error.value.status === 404)
const resubmitted = computed(() => route.query.existing === '1')

const acting = ref(false)
const declining = ref(false)
const reason = ref('')
const reasonError = ref<string>()
const actionError = ref<{ message: string; requestId?: string }>()

async function act(action: () => Promise<PreauthRequest>) {
  acting.value = true
  actionError.value = undefined
  try {
    data.value = await action()
    declining.value = false
  } catch (e) {
    if (e instanceof ApiError && e.fieldErrors.reason) {
      reasonError.value = e.fieldErrors.reason
      return
    }
    actionError.value = describeError(e)
    // Someone else decided first: show the real status instead of stale buttons.
    if (e instanceof ApiError && e.status === 409) void reload()
  } finally {
    acting.value = false
  }
}

function approve() {
  if (!window.confirm("Approve this request? This can't be undone.")) return
  void act(() => approvePreauthRequest(id.value))
}

function startDecline() {
  declining.value = true
  reason.value = ''
  reasonError.value = undefined
}

function confirmDecline() {
  reasonError.value = undefined
  if (!reason.value.trim()) {
    reasonError.value = 'Give a reason for declining.'
    return
  }
  void act(() => declinePreauthRequest(id.value, reason.value))
}
</script>

<template>
  <div class="stack">
    <RouterLink :to="{ name: 'preauth-list' }" class="back">← All requests</RouterLink>

    <p v-if="resubmitted" class="alert alert--info" role="status">
      This hospital has already submitted this reference. Showing it; nothing was changed.
    </p>
    <p v-if="actionError" class="alert alert--error" role="alert">
      {{ actionError.message }}
      <template v-if="actionError.requestId"> (Reference: {{ actionError.requestId }})</template>
    </p>

    <div v-if="notFound" class="card not-found">
      <p>Request not found.</p>
      <RouterLink :to="{ name: 'preauth-list' }">Back to all requests</RouterLink>
    </div>

    <AsyncState v-else :loading="loading && !data" :error="error" @retry="reload">
      <template v-if="data">
        <div class="card stack">
          <div class="summary">
            <div>
              <p class="ref muted">{{ data.hospitalPreauthReference }}</p>
              <h1>{{ data.procedure }}</h1>
            </div>
            <PreauthStatusBadge :request="data" />
          </div>
          <p class="amount">{{ formatKes(data.estimatedCost) }}</p>
          <dl class="grid">
            <div>
              <dt>Member number</dt>
              <dd>{{ data.memberNumber }}</dd>
            </div>
            <div>
              <dt>Hospital</dt>
              <dd>{{ data.hospitalName }}</dd>
            </div>
            <div>
              <dt>Submitted</dt>
              <dd>{{ formatDateTime(data.createdAt) }}</dd>
            </div>
            <div>
              <dt>Decided</dt>
              <dd v-if="data.decidedAt">{{ formatDateTime(data.decidedAt) }}</dd>
              <dd v-else class="muted">Not yet</dd>
            </div>
          </dl>
        </div>

        <section v-if="data.status === 'PENDING' && !declining" class="card stack">
          <h2>Decision</h2>
          <p class="muted">
            This request is at or above KES 50,000 and needs a decision. Once decided, it can't be
            changed.
          </p>
          <div class="actions">
            <button type="button" :disabled="acting" @click="approve">
              {{ acting ? 'Approving…' : 'Approve' }}
            </button>
            <button type="button" class="danger secondary" :disabled="acting" @click="startDecline">
              Decline…
            </button>
          </div>
        </section>

        <form
          v-else-if="data.status === 'PENDING'"
          class="card stack"
          novalidate
          @submit.prevent="confirmDecline"
        >
          <h2>Decline this request</h2>
          <FormField id="reason" label="Reason for declining" :error="reasonError">
            <template #default="{ describedBy }">
              <textarea
                id="reason"
                v-model="reason"
                rows="3"
                maxlength="500"
                :aria-describedby="describedBy"
              />
            </template>
          </FormField>
          <div class="actions">
            <button type="submit" class="danger" :disabled="acting">
              {{ acting ? 'Declining…' : 'Confirm decline' }}
            </button>
            <button type="button" class="secondary" :disabled="acting" @click="declining = false">
              Cancel
            </button>
          </div>
        </form>

        <section v-else-if="data.status === 'APPROVED'" class="card stack decision approved">
          <template v-if="data.autoApproved">
            <h2>Approved automatically</h2>
            <p class="muted">
              Estimated cost is under KES 50,000, so this was approved on submission. No one
              reviewed it.
            </p>
          </template>
          <template v-else>
            <h2>Approved after review</h2>
            <p v-if="data.decidedAt" class="muted">
              A reviewer approved this request on {{ formatDateTime(data.decidedAt) }}.
            </p>
          </template>
        </section>

        <section v-else class="card stack decision declined">
          <h2>Declined</h2>
          <p>{{ data.declineReason }}</p>
        </section>
      </template>
    </AsyncState>
  </div>
</template>

<style scoped>
.back {
  font-size: 0.9rem;
}

.summary {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  justify-content: space-between;
  gap: 0.5rem 1rem;
}

h1 {
  font-size: 1.3rem;
}

h2 {
  font-size: 1rem;
}

.ref {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 0.9rem;
}

.amount {
  font-size: 1.6rem;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
}

dl.grid {
  row-gap: 0.75rem;
}

dt {
  font-size: 0.8rem;
  color: var(--color-muted);
}

dd {
  margin: 0;
  font-weight: 500;
  overflow-wrap: anywhere;
}

.actions {
  display: flex;
  flex-wrap: wrap;
  gap: 0.75rem;
}

.decision {
  border-left: 4px solid var(--color-border);
}

.decision.approved {
  border-left-color: var(--color-success);
}

.decision.declined {
  border-left-color: var(--color-danger);
}

.not-found {
  display: grid;
  gap: 0.5rem;
  justify-items: center;
  padding: 1.5rem;
}
</style>

<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { RouterLink, useRouter } from 'vue-router'
import { ApiError, describeError } from '@/api/http'
import { submitPreauthRequest } from '@/api/preauth'
import FormField from '@/components/FormField.vue'

const router = useRouter()

const form = reactive({
  hospitalPreauthReference: '',
  memberNumber: '',
  hospitalName: '',
  procedure: '',
  estimatedCost: '' as string | number,
})

const submitting = ref(false)
const fieldErrors = ref<Record<string, string>>({})
const formError = ref<{ message: string; requestId?: string }>()

const hasFieldErrors = computed(() => Object.keys(fieldErrors.value).length > 0)

async function submit() {
  submitting.value = true
  fieldErrors.value = {}
  formError.value = undefined
  try {
    const { request, created } = await submitPreauthRequest({
      ...form,
      estimatedCost: form.estimatedCost === '' ? null : Number(form.estimatedCost),
    })
    await router.push({
      name: 'preauth-detail',
      params: { id: request.id },
      query: created ? {} : { existing: '1' },
    })
  } catch (error) {
    if (error instanceof ApiError) fieldErrors.value = error.fieldErrors
    formError.value = describeError(error)
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <div class="stack">
    <RouterLink :to="{ name: 'preauth-list' }" class="back">← All requests</RouterLink>
    <h1>New pre-authorization request</h1>

    <form class="card stack" novalidate @submit.prevent="submit">
      <div class="grid">
        <FormField
          id="hospitalPreauthReference"
          label="Hospital reference"
          hint="Your hospital's own reference. Resubmitting it won't create a duplicate."
          :error="fieldErrors.hospitalPreauthReference"
        >
          <template #default="{ describedBy }">
            <input
              id="hospitalPreauthReference"
              v-model="form.hospitalPreauthReference"
              maxlength="50"
              autocomplete="off"
              :aria-describedby="describedBy"
            />
          </template>
        </FormField>

        <FormField id="memberNumber" label="Member number" :error="fieldErrors.memberNumber">
          <template #default="{ describedBy }">
            <input
              id="memberNumber"
              v-model="form.memberNumber"
              maxlength="30"
              autocomplete="off"
              :aria-describedby="describedBy"
            />
          </template>
        </FormField>

        <FormField id="hospitalName" label="Hospital name" :error="fieldErrors.hospitalName">
          <template #default="{ describedBy }">
            <input
              id="hospitalName"
              v-model="form.hospitalName"
              maxlength="120"
              :aria-describedby="describedBy"
            />
          </template>
        </FormField>

        <FormField id="procedure" label="Procedure" :error="fieldErrors.procedure">
          <template #default="{ describedBy }">
            <input
              id="procedure"
              v-model="form.procedure"
              maxlength="200"
              :aria-describedby="describedBy"
            />
          </template>
        </FormField>

        <FormField
          id="estimatedCost"
          label="Estimated cost (KES)"
          hint="Requests under KES 50,000 are approved automatically."
          :error="fieldErrors.estimatedCost"
        >
          <template #default="{ describedBy }">
            <input
              id="estimatedCost"
              v-model="form.estimatedCost"
              type="number"
              inputmode="decimal"
              step="0.01"
              min="0.01"
              :aria-describedby="describedBy"
            />
          </template>
        </FormField>
      </div>

      <p v-if="formError" class="alert alert--error" role="alert">
        {{ hasFieldErrors ? 'Fix the highlighted fields.' : formError.message }}
        <template v-if="formError.requestId"> (Reference: {{ formError.requestId }})</template>
      </p>

      <div class="actions">
        <button type="submit" :disabled="submitting">
          {{ submitting ? 'Submitting…' : 'Submit request' }}
        </button>
        <RouterLink :to="{ name: 'preauth-list' }">Cancel</RouterLink>
      </div>
    </form>
  </div>
</template>

<style scoped>
h1 {
  font-size: 1.4rem;
}

.back {
  font-size: 0.9rem;
}

.actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 0.75rem;
}
</style>

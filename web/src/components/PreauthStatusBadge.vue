<script setup lang="ts">
import { computed } from 'vue'
import type { PreauthRequest, PreauthStatus } from '@/api/preauth'
import StatusBadge from './StatusBadge.vue'

const props = defineProps<{ request: Pick<PreauthRequest, 'status' | 'autoApproved'> }>()

const tones = {
  PENDING: 'warning',
  APPROVED: 'success',
  DECLINED: 'danger',
} as const satisfies Record<PreauthStatus, string>

const isAuto = computed(() => props.request.status === 'APPROVED' && props.request.autoApproved)
</script>

<template>
  <StatusBadge
    :status="request.status"
    :tone="tones[request.status]"
    :label="isAuto ? 'Auto-approved' : undefined"
    :outline="isAuto"
  />
</template>

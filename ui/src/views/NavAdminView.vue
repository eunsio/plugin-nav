<script setup lang="ts">
const adminUrl = '/nav-admin?embed=1'
</script>

<template>
  <div class="nav-admin-page">
    <iframe class="nav-admin-frame" :src="adminUrl" title="网址导航管理"></iframe>
  </div>
</template>

<style scoped>
.nav-admin-page {
  width: 100%;
  height: 100%;
  min-height: calc(100vh - 56px);
  background: #f8fbff;
}

.nav-admin-frame {
  display: block;
  width: 100%;
  height: calc(100vh - 56px);
  border: 0;
  background: #f8fbff;
}
</style>

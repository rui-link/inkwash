import {
  getArticleStats,
  getCategoryStats,
  getCmsDashboard,
  getDashboardSummary,
  getMyArticleStats,
  getUserStats,
  useAuthStore,
} from '@inkwash/share';
/*
 * This file is part of Inkwash.
 * Copyright (C) 2026 ruilink team.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
import { computed, ref, watch } from 'vue';

/**
 * Dashboard data plane (review vue#9): fetch functions + loading + raw stats
 * state + view-role/empty/compare derived state, moved verbatim from
 * views/home/index.vue. Chart-option building stays in the component.
 */
export function useDashboardData() {
  const authStore = useAuthStore();

  const loading = ref(true);
  const summary = ref({});
  const articleStats = ref([]);
  const userStats = ref([]);
  const categoryStats = ref([]);
  const myArticleStats = ref([]);
  const prevCreated = ref(null);
  const myInteraction = ref({});
  const myArticleRange = ref('thisMonth');

  const articleRange = ref('last7d');
  const userRange = ref('last7d');
  const categoryRange = ref('last7d');

  // Must stay in sync with SecurityUtil.ADMIN_AUTHORITIES and
  // DashboardStatsServiceImpl.ADMIN_ROLES. ROLE_SUPER is deliberately absent: it is not
  // seeded in init-data.sql, so no account can ever hold it. — ISS-021 / D-03
  const isAdminView = computed(() => authStore.roles.some((r) => ['ROLE_SYSTEM', 'ROLE_ADMIN'].includes(r)));
  const isEditorView = computed(() => authStore.roles.includes('ROLE_EDITOR'));
  const isUserView = computed(() => !isAdminView.value && !isEditorView.value);
  const showCharts = computed(() => isAdminView.value || isEditorView.value || isUserView.value);

  const adminArticleEmpty = computed(() => articleStats.value.length === 0);
  const editorArticleEmpty = computed(() => articleStats.value.length === 0);
  const userEmpty = computed(() => userStats.value.length === 0);
  const categoryEmpty = computed(() => categoryStats.value.length === 0);

  const myArticleEmpty = computed(() => myArticleStats.value.length === 0);
  const interactionEmpty = computed(() => Object.keys(myInteraction.value).length === 0);

  const myCreatedTotal = computed(() => myArticleStats.value.reduce((s, it) => s + (it.created || 0), 0));
  const vsShown = computed(() => prevCreated.value !== null && prevCreated.value !== undefined);
  const vsNegative = computed(() => {
    const diff = myCreatedTotal.value - Number(prevCreated.value ?? 0);
    return diff < 0;
  });
  const vsText = computed(() => {
    const diff = myCreatedTotal.value - Number(prevCreated.value ?? 0);
    return (diff > 0 ? '+' : '') + diff;
  });
  const showMonthToDate = computed(() => ['thisMonth', 'thisYear'].includes(myArticleRange.value));

  async function fetchArticleStats() {
    try {
      articleStats.value = (await getArticleStats(articleRange.value)) || [];
    } catch (e) {
      console.error(e);
      articleStats.value = [];
    }
  }

  async function fetchUserStats() {
    try {
      userStats.value = (await getUserStats(userRange.value)) || [];
    } catch (e) {
      console.error(e);
      userStats.value = [];
    }
  }

  async function fetchCategoryStats() {
    try {
      categoryStats.value = (await getCategoryStats(categoryRange.value)) || [];
    } catch (e) {
      console.error(e);
      categoryStats.value = [];
    }
  }

  async function fetchSummary() {
    try {
      summary.value = (await getDashboardSummary()) || {};
    } catch (e) {
      console.error(e);
      summary.value = {};
    }
  }

  async function fetchMyArticleStats() {
    try {
      const d = await getMyArticleStats(myArticleRange.value);
      myArticleStats.value = d.items || [];
      prevCreated.value = d.prevCreated;
    } catch (e) {
      console.error(e);
      myArticleStats.value = [];
      prevCreated.value = null;
    }
  }

  async function fetchMyInteraction() {
    try {
      myInteraction.value = (await getCmsDashboard()) || {};
    } catch (e) {
      console.error(e);
      myInteraction.value = {};
    }
  }

  async function load() {
    loading.value = true;
    try {
      if (isUserView.value) {
        await Promise.all([fetchMyArticleStats(), fetchMyInteraction()]);
        return;
      }
      await Promise.all([
        fetchArticleStats(),
        fetchSummary(),
        isAdminView.value ? fetchUserStats() : fetchCategoryStats(),
      ]);
    } finally {
      loading.value = false;
    }
  }

  watch(articleRange, fetchArticleStats);
  watch(userRange, fetchUserStats);
  watch(categoryRange, fetchCategoryStats);
  watch(myArticleRange, fetchMyArticleStats);

  return {
    // 原始取数 state 与区间（区间供模板 v-model）
    loading,
    summary,
    articleStats,
    userStats,
    categoryStats,
    myArticleStats,
    myInteraction,
    myArticleRange,
    articleRange,
    userRange,
    categoryRange,
    // 视角/空态/同比派生 state
    isAdminView,
    isEditorView,
    isUserView,
    showCharts,
    adminArticleEmpty,
    editorArticleEmpty,
    userEmpty,
    categoryEmpty,
    myArticleEmpty,
    interactionEmpty,
    myCreatedTotal,
    vsShown,
    vsNegative,
    vsText,
    showMonthToDate,
    // 首次/变更加载入口
    load,
  };
}

<template>
   <div class="SubjectCourse">
      <div v-if="fullLoad">
         <TeacherView ref="teacher-view" v-if="rights.canStream" :rights="rights" />
         <StudentView ref="student-view" v-else :rights="rights" />
      </div>
   </div>
</template>

<script>
import axios from "axios";
import { mapGetters } from "vuex";
import TeacherView from "@/components/rtc/TeacherView";
import StudentView from "@/components/rtc/StudentView";

export default {
   name: "SubjectCourse",
   components: { StudentView, TeacherView },
   computed: {
      ...mapGetters(["getGroup", "getUser"]),
      resolvedGroupId() {
         return this.getGroup?.groups_id ?? this.$route.params.id ?? null;
      },
   },
   data() {
      return {
         rights: {
            canSendMessage: false,
            canReadMessage: false,
            canChangeGroup: false,
            canModifyRoom: false,
            canModifyNotes: false,
            canStream: false,
         },
         fullLoad: false,
         lastFetchedKey: null,
      };
   },
   watch: {
      resolvedGroupId: {
         immediate: true,
         handler(groupId) {
            const userId = this.getUser?.id;
            if (userId && groupId) {
               this.fetchRights(userId, groupId);
            }
         },
      },
      "getUser.id"(userId) {
         const groupId = this.resolvedGroupId;
         if (userId && groupId) {
            this.fetchRights(userId, groupId);
         }
      },
   },
   methods: {
      resetRights() {
         this.rights = {
            canSendMessage: false,
            canReadMessage: false,
            canChangeGroup: false,
            canModifyRoom: false,
            canModifyNotes: false,
            canStream: false,
         };
      },
      async fetchRights(userId, groupId) {
         const key = `${userId}:${groupId}`;
         if (this.lastFetchedKey === key && this.fullLoad) {
            return;
         }

         try {
            const { data } = await axios.get(
               `/api/groups/getRoleByGroupAndUser?user_id=${userId}&group_id=${groupId}`
            );

            if (!Array.isArray(data) || data.length === 0) {
               this.resetRights();
               this.fullLoad = true;
               return;
            }

            const fullRights = data.some((elt) => elt.rights === "*");
            if (fullRights) {
               this.rights = {
                  canSendMessage: true,
                  canReadMessage: true,
                  canChangeGroup: true,
                  canModifyRoom: true,
                  canModifyNotes: true,
                  canStream: true,
               };
            } else {
               const sorted = [...data].sort(
                  (a, b) => (a.rights?.length || 0) - (b.rights?.length || 0)
               );
               const temp = sorted[sorted.length - 1]?.rights || "";

               this.rights = {
                  canSendMessage: temp.includes("s"),
                  canReadMessage: temp.includes("r"),
                  canChangeGroup: temp.includes("p"),
                  canModifyRoom: temp.includes("c"),
                  canModifyNotes: temp.includes("n"),
                  canStream: temp.includes("l"),
               };
            }

            this.lastFetchedKey = key;
            this.fullLoad = true;
         } catch (err) {
            console.warn("[SubjectCourse] fetchRights:", err?.response?.status || err);
            this.resetRights();
            this.fullLoad = true;
         }
      },
   },
};
</script>

<style scoped>
.SubjectCourse {
   height: calc(100vh - 100px);
   width: 100%;
}

.teacher-view {
   display: flex;
   align-items: center;
   justify-content: space-between;

   min-height: 50px;
   background-color: #13111A;
}
</style>
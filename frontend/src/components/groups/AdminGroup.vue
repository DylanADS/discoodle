<template>
   <div class="AdminGroup">
      <div class="navbar">
         <div>
            <router-link class="navbar-links" :to="`/groupes/subject/${getGroup.groups_id}/discussion`"><div>Chat</div></router-link>
            <router-link class="navbar-links" :to="`/groupes/subject/${getGroup.groups_id}/parametres`" v-if="rights.canChangeGroup"><div>Paramètres</div></router-link>
         </div>
      </div>
      <div class="content">
         <router-view @groupAdded="$emit('groupAdded', $event);" />
      </div>
   </div>
</template>

<script>
import { mapGetters } from "vuex";
import axios from "axios";

export default {
   name: "AdminGroup",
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
      };
   },
   watch: {
      resolvedGroupId: {
         immediate: true,
         handler(groupId) {
            if (this.getUser?.id && groupId) {
               this.fetchRights(this.getUser.id, groupId);
            }
         },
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
         try {
            const { data } = await axios.get(
               `/api/groups/getRoleByGroupAndUser?user_id=${userId}&group_id=${groupId}`
            );

            if (!Array.isArray(data) || data.length === 0) {
               this.resetRights();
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
               return;
            }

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
         } catch (err) {
            console.warn("[AdminGroup] fetchRights:", err?.response?.status || err);
         }
      },
   },
};
</script>

<style scoped>
.AdminGroup {
   width: 100%;
   height: 100%;
}

.navbar {
   width: 100%;
   height: 100px;
   display: flex;
   align-items: center;
   justify-content: center;
}

.navbar > div {
   position: relative;
   width: 80%;
   display: flex;
   flex-direction: row;
   align-items: center;
   justify-content: center;
}

.navbar-links {
   display: flex;
   align-items: center;
   justify-content: center;
   width: 120px;
   height: 40px;
}

.navbar-links > div {
   position: relative;
   color: #909090;
   font-weight: 600;
   font-size: 20px;
}

.router-link-active > div {
   color: #F4F4F4 !important;
}

.router-link-active > div:before {
   content: "";
   position: absolute;
   width: 100%;
   bottom: -2px;
   height: 2px;
   background-color: #F4F4F4;
   animation: width 0.4s ease-in-out;
}

.content {
   height: calc(100% - 100px);
   width: 100%;
}


@keyframes width {
   from {
      width: 0;
   }
   to {
      width: 100%;
   }
}
</style>
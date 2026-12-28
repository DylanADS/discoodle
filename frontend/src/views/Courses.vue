<template>
   <div class="Courses-wrapper">
      <div class="Courses" v-if="hasUser">
         <div>
            <div class="router">
               <div>
                  <router-link
                     v-for="(group, idx) in groups"
                     :key="group.groups_id ?? idx"
                     @click="setGroup(group)"
                     :to="group.type === 'SUBJECTS'
                        ? `/groupes/subject/${group.groups_id}/accueil`
                        : `/groupes/subject/${group.groups_id}/discussion`"
                  >
                     <div class="group">
                        {{ group.description }}
                     </div>
                  </router-link>
               </div>
               <JoinGroup v-if="joinGroup" @close="joinGroup = false" @user-entry="addInGroups" />
               <button class="addGroup" @click="joinGroup = true">+</button>
            </div>
         </div>
         <router-view :key="$route.fullPath" @groupAdded="pushInGroups($event)" />
      </div>
      <Account v-else @logSuccess="onLoginSuccess" />
   </div>
</template>
<script>
import Account from "@/views/Account";
import { mapActions, mapGetters } from "vuex";
import axios from "axios";
import JoinGroup from "@/components/groups/JoinGroup";

export default {
   name: "Courses",
   components: { JoinGroup, Account },
   computed: {
      ...mapGetters(["getUser"]),
      hasUser() {
         return Boolean(this.getUser && this.getUser.id != null);
      }
   },
   data() {
      return {
         groups: [],
         joinGroup: false
      };
   },
   watch: {
      getUser: {
         immediate: true,
         handler(user) {
            if (user && user.id != null && Array.isArray(this.groups) && this.groups.length === 0) {
               this.getRooms(user.role);
            }
         }
      },
      groups: {
         handler(newVal) {
            if (!Array.isArray(newVal)) {
               this.groups = [];
            }
         }
      }
   },
   methods: {
      ...mapActions(["setGroup"]),
      onLoginSuccess() {
         if (this.getUser?.role) {
            this.getRooms(this.getUser.role);
         }
      },
      async getRooms(role) {
         const userId = this.getUser?.id;
         if (userId == null) return;

         const url = role === "STUDENT"
            ? `/api/users/seeAllSubjects?user_id=${userId}`
            : `/api/users/seeAllGroups?user_id=${userId}`;

         try {
            const { data } = await axios.get(url);
            this.groups = Array.isArray(data) ? data : [];
         } catch (err) {
            console.warn("[Courses] getRooms:", err?.response?.status || err);
            this.groups = [];
         }
      },
      async addInGroups(group) {
         const userId = this.getUser?.id;
         if (!userId || !Number(group?.id)) return;
         if (!Array.isArray(this.groups)) this.groups = [];
         if (this.groups.some((elt) => elt.groups_id === Number(group.id))) return;

         try {
            const { data } = await axios.post(
               `/api/groups/addNewMemberInGroup?group_id=${group.id}&user_id=${userId}&token=${group.token}`
            );
            if (data) this.groups.push(data);
         } catch (err) {
            console.warn("[Courses] addInGroups:", err?.response?.status || err);
         }
      },
      pushInGroups(group) {
         if (!Array.isArray(this.groups)) this.groups = [];
         if (group) this.groups.push(group);
      }
   },
   mounted() {
      if (this.hasUser && this.groups.length === 0) {
         this.getRooms(this.getUser.role);
      }
   }
};
</script>

<style scoped>
.Courses-wrapper {
   width: 100%;
   height: 100%;
   box-sizing: border-box;
}

.Courses {
   position: relative;
   width: 100%;
   height: 100%;
   min-height: 0;

   display: flex;
   flex-direction: row;
   align-items: stretch;
   justify-content: flex-start;
}

.router {
   position: relative;
   width: 150px;
   height: 100%;
   padding: 50px;
   box-sizing: border-box;
   flex-shrink: 0;

   overflow-y: auto;

   display: flex;
   flex-direction: column;
   align-items: center;
   justify-content: flex-start;
}

.group {
   width: 50px;
   height: 50px;
   margin-bottom: 20px;
   border-radius: 9px;
   background-color: #454150;

   display: flex;
   align-items: center;
   justify-content: center;

   color: #F4F4F4;
   font-size: 17px;
   font-weight: 600;
   z-index: 500;
}

.group:hover {
   border-radius: 8px;
}

.router-link-active > .group {
   position: relative;
   background-color: #E85C5C !important;
}

.addGroup {
   background-color: #F4F4F4;
   display: flex;
   align-items: center;
   justify-content: center;
   font-size: 40px;
   font-weight: 600;
   color: #454150;
   cursor: pointer;
   width: 50px;
   height: 50px;
   border: none;
   outline: none;
   border-radius: 50%;
}

.dialog > button {
   width: 230px;
   height: 300px;
   cursor: pointer;
   border: none;
   outline: none;
   border-radius: 6px;
   background-color: #8F8F8F;
}
</style>
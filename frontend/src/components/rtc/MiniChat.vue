<template>
   <div class="MiniChat">
      <div class="infos">
         Chat
         <w-button
            v-if="getUser.role === 'TEACHER'"
            bg-color="info"
            plain
            @click="$emit('showUser')"
         >
            Utilisateurs
         </w-button>
      </div>
      <div class="messages">
         <div
            class="message"
            v-for="(message, idx) in messages"
            :key="`${message.date || ''}-${message.user || ''}-${idx}`"
         >
            <span :style="{ color: message.color, fontWeight: '600' }">
               {{ message.user }}
               <i style="color: #909090; font-size: 10px; font-weight: 500">{{ message.date }}</i>
            </span>
            <p style="font-size: 14px;">
               {{ message.content }}
            </p>
         </div>
      </div>
      <div class="question" v-if="question.show && question.form">
         <span style="color: #F4F4F4; font-size: 14px">Question : {{ question.form.question }}</span>
         <div style="min-height: calc(100% - 15px); width: 100%;">
            <w-checkboxes
               v-if="canAnswer"
               v-model="quizReponse"
               :items="(question.form.answer || []).map(e => ({ label: e.prop, value: e }))"
            />
            <w-alert
               style="margin: 5px auto 5px auto; width: 90%;"
               :warning="quizAlert.warning"
               :success="quizAlert.success"
               plain
               v-if="question.form.multiple"
            >
               {{ quizAlert.message }}
            </w-alert>
         </div>
      </div>
      <w-form class="input" @success="send">
         <w-input
            bg-color="white"
            color="grey-dark5"
            v-model="input"
            :autocomplete="false"
            :static-label="true"
            :disabled="room_id === 'DEFAULT'"
         >
            Envoyer un message
         </w-input>
      </w-form>
   </div>
</template>

<script>
import { mapGetters } from "vuex";
import SockJS from "sockjs-client";
import Stomp from "stompjs";

export default {
   name: "MiniChat",
   props: {
      room_id: {
         type: String,
         required: true
      }
   },

   data() {
      return {
         messages: [],
         input: "",
         color: "",
         question: {
            show: false,
            form: null
         },
         quizReponse: [],
         quizAlert: {
            warning: true,
            success: false,
            message: "Choix multiples"
         },
         canAnswer: true,
         isDestroyed: false,
         stompClient: null,
         reconnectTimer: null
      };
   },

   computed: {
      ...mapGetters(["getUser", "getGroup"]),
      resolvedGroupId() {
         return this.getGroup?.groups_id ?? this.$route.params.id ?? null;
      }
   },

   watch: {
      room_id(newVal, oldVal) {
         if (newVal && newVal !== oldVal && newVal !== "DEFAULT") {
            this.disconnect();
            this.connect();
         }
      },
      resolvedGroupId(newVal, oldVal) {
         if (newVal && newVal !== oldVal && !this.stompClient) {
            this.connect();
         }
      }
   },

   methods: {
      randomColor() {
         return ["#5CE8AD", "#E85CC5", "#5C8BE8", "#E8C05C", "#E85C5C"][Math.floor(Math.random() * 5)];
      },

      scheduleReconnect() {
         if (this.isDestroyed || this.reconnectTimer) return;
         this.reconnectTimer = setTimeout(() => {
            this.reconnectTimer = null;
            if (!this.isDestroyed) {
               this.connect();
            }
         }, 5000);
      },

      connect() {
         const groupId = this.resolvedGroupId;
         if (!groupId || this.isDestroyed) return;
         if (this.stompClient && this.stompClient.connected) return;

         const ws = new SockJS("/ws");
         const client = Stomp.over(ws);
         client.debug = null;
         this.stompClient = client;

         client.connect(
            {},
            () => {
               if (this.isDestroyed || this.stompClient !== client) {
                  try {
                     if (client.connected) {
                        client.disconnect(() => {});
                     }
                  } catch (e) {
                     void e;
                  }
                  return;
               }
               client.subscribe(`/conversations/stream_chat/${groupId}`, (sdkEvent) => {
                  this.onMessageReceived(sdkEvent);
               });
            },
            () => {
               if (this.stompClient === client) {
                  this.stompClient = null;
               }
               this.scheduleReconnect();
            }
         );
      },

      disconnect() {
         if (this.reconnectTimer) {
            clearTimeout(this.reconnectTimer);
            this.reconnectTimer = null;
         }
         const client = this.stompClient;
         this.stompClient = null;
         try {
            if (client && client.connected) {
               client.disconnect(() => {});
            }
         } catch (e) {
            void e;
         }
      },

      onMessageReceived(payload) {
         const message = JSON.parse(payload.body);
         if (message.type === "MESSAGE") {
            this.messages.unshift({
               content: message.content,
               date: message.date,
               user: message.user,
               color: message.color
            });
         } else if (message.form) {
            this.question.show = true;
            this.question.form = message.form;
            setTimeout(() => {
               this.canAnswer = false;
               const answers = Array.isArray(this.question.form?.answer) ? this.question.form.answer : [];
               const expected = answers.filter(e => e.need).map(e => e.id).sort((a, b) => a - b);
               const actual = this.quizReponse.filter(e => e.need).map(e => e.id).sort((a, b) => a - b);
               if (this.arrayEquals(actual, expected)) {
                  this.quizAlert.success = true;
                  this.quizAlert.warning = false;
                  this.quizAlert.message = "Bonne(s) réponse(s) !";
               } else {
                  this.quizAlert.warning = true;
                  this.quizAlert.success = false;
                  this.quizAlert.message = "Mauvaise(s) réponse(s)";
               }
               setTimeout(() => {
                  this.question.show = false;
                  this.quizAlert.warning = true;
                  this.quizAlert.success = false;
                  this.quizAlert.message = "Choix multiples";
                  this.canAnswer = true;
               }, 5000);
            }, 10000);
         }
      },

      send() {
         if (!this.input || this.room_id === "DEFAULT") return;
         if (!this.stompClient || !this.stompClient.connected) return;

         this.stompClient.send(`/conversations/rooms/${this.room_id}`, {}, JSON.stringify({
            content: this.input,
            date: new Date().toLocaleTimeString().substring(0, 5),
            user: this.getUser?.name || "Invité",
            color: this.color,
            type: "MESSAGE"
         }));
         this.input = "";
      },

      addQuestion(question) {
         if (!this.stompClient || !this.stompClient.connected || this.room_id === "DEFAULT") return;
         this.stompClient.send(`/conversations/rooms/${this.room_id}`, {}, JSON.stringify({
            form: question,
            type: "QUESTION"
         }));
      },

      arrayEquals(a, b) {
         return a.length === b.length && a.every((val, index) => val === b[index]);
      }
   },

   mounted() {
      this.isDestroyed = false;
      this.color = this.randomColor();
      this.connect();
   },

   unmounted() {
      this.isDestroyed = true;
      this.disconnect();
   }
};
</script>

<style scoped>
.MiniChat {
   max-height: 600px;
   max-width: 300px;
   height: 100%;
   width: 100%;
   background-color: #4f4b5a;
   border-radius: 5px;

   display: flex;
   flex-direction: column;
   align-items: center;
   justify-content: space-between;

   padding: 10px;
}

.infos {
   min-height: 40px;
   height: 8%;
   width: 90%;
   font-size: 20px;
   font-weight: 600;
   color: #F4F4F4;

   display: flex;
   align-items: center;
   justify-content: space-around;
   border-bottom: solid 2px #F4F4F4;
}

.messages {
   height: 410px;
   overflow-y: auto;
   width: 100%;
   display: flex;
   flex-direction: column-reverse;
   align-items: flex-start;
   justify-content: flex-start;
}

.message {
   margin-top: 10px;
   width: 100%;

   color: #F4F4F4;
}

.input {
   max-height: 40px;

   color: #F4F4F4;

   width: 100%;
   border-radius: 2px;
}

.question {
   width: 100%;
   background-color: #5d5d5d;
   border-radius: 2px;
   padding: 5px;
   margin-top: 10px;

   display: flex;
   flex-direction: column;
   align-items: flex-start;
   justify-content: flex-start;
}

.question * {
   font-size: 12px;
   color: #F4F4F4;
}
</style>
<template>
  <div class="ChatContent" :key="$route.fullPath">
    <div class="conv-info">
      <div>
        <span style="font-size: 23px; font-weight: 500; color: #f4f4f4">{{
          $route.query.name
        }}</span>
        <div class="top-right-buttons">
          <button
            :style="pinAdd ? { animation: '' } : { animation: 'none' }"
            style="height: 100%"
            @click="switchPinDisplay"
          >
            <img src="../assets/pin.png" alt="" style="height: 60%" />
          </button>
          <button
            style="color: #f4f4f4; font-size: 33px; font-weight: 500; height: 100%"
            @click="showAddUser = true"
          >
            +
          </button>
          <button style="cursor: pointer" @click="showUserList = true">
            <img src="../assets/user.svg" alt="" style="width: 25px" />
          </button>
          <w-drawer v-model="showUserList" right width="350px" bg-color="grey-dark5">
            <div class="user-list">
              <span
                style="
                  font-size: 18px;
                  color: #f4f4f4;
                  font-weight: 600;
                  margin-bottom: 10px;
                "
                >Utilisateur(s) de la room :</span
              >
              <div :key="user.id" class="user" v-for="user in users">
                <img
                  src="../assets/crown.svg"
                  style="height: 80%; margin-right: 10px"
                  alt=""
                  v-if="user.id === roomAdminID"
                />
                {{ user.username }}
                <div>
                  <button
                    v-if="user.id !== getUser.id && getUser.id === roomAdminID"
                    style="margin-right: 6px"
                    @click="promoteAdmin(user.id)"
                  >
                    <img src="../assets/crown.svg" style="height: 70%" alt="" />
                  </button>
                  <button
                    v-if="
                      getUser.id === roomAdminID &&
                      user.id !== getUser.id &&
                      user.id !== roomAdminID
                    "
                    @click="removerUser(user.id)"
                  >
                    X
                  </button>
                </div>
              </div>
            </div>
          </w-drawer>
          <AddUser
            v-if="showAddUser"
            @addUsers="addUsers"
            @desactivatePopUp="showAddUser = false"
            :show-autocomplete="true"
          />
        </div>

        <div class="pinned-message" v-if="showPinned">
          <div>
            {{ pinned.length === 0 ? "Aucun message épinglé" : "" }}
            <div
              class="pinned-message-content"
              :key="messages"
              v-for="messages in pinned"
            >
              {{ messages.sender }} : <br />
              {{ messages.content }} <br />
              <button class="unpin-message" @click="unpinMessage(messages.message_id)">
                X
              </button>
            </div>
          </div>
        </div>
      </div>
    </div>
    <div class="conv-messages">
      <span
        v-if="messages.length === 0"
        style="align-self: center; font-size: 15px; font-weight: 500; color: #f4f4f4"
      >
        Soyez le premier à envoyer un message à {{ $route.query.name }}</span
      >
      <Message
        :key="message"
        v-for="message in messages"
        :content="message.content"
        :sender="message.sender"
        :belong_to_myself="message.sender === getUser.username"
        :message_date="message.message_date"
        :message_id="message.message_id"
        :edited="message.edited"
        @pinnedMessage="pinnedMessage"
        @deletedMessage="deletedMessage"
        @editedMessage="editedMessage"
      />
    </div>
    <div class="conv-input">
      <span>
        {{ getWritersAsText() }}
      </span>
      <div>
        <input
          type="text"
          autocomplete="off"
          :placeholder="`Envoyer un message à ${$route.query.name}`"
          @keydown="actionInput"
        />
        <div class="right-side-input">
          <EmojiPicker
            @selected-emoji="insertEmoji"
            @closeEmoji="showEmoji = false"
            v-if="showEmoji"
            class="emojiPicker"
          />
          <button style="height: 32px; width: 32px" @click="showEmoji = !showEmoji">
            <img src="../assets/happy.svg" alt="Smiley" />
          </button>
          <label class="submit-file" style="cursor: pointer">
            +
            <input
              type="file"
              ref="uploadImage"
              @change="uploadImage()"
              style="height: 0; width: 0"
            />
          </label>
        </div>
      </div>
    </div>
  </div>
</template>

<script>
import SockJS from "sockjs-client";
import Stomp from "stompjs";
import { mapGetters } from "vuex";
import axios from "axios";
import marked from "marked";
import Message from "@/components/common/Message";
import emojis from "@/assets/emojis_uncathegorized";
import EmojiPicker from "@/components/common/EmojiPicker";
import AddUser from "@/components/AddUser";

let stompClient = null;

export default {
  name: "ChatContent",
  components: {
    AddUser,
    EmojiPicker,
    Message,
  },
  data() {
    return {
      messages: [],
      users: [],
      pinned: [],
      writers: [],
      showPinned: false,
      showEmoji: false,
      pinAdd: false,
      showAddUser: false,
      showUserList: false,
      roomAdminID: Number,
    };
  },
  mounted() {
    const roomId = this.resolvedRoomId;
    if (roomId) {
      this.loadRoomData(roomId);
      this.connect();
    }
  },
  beforeRouteUpdate(to, from, next) {
    this.disconnect();

    const nextId = [
      to?.params?.room_id,
      to?.params?.roomId,
      to?.params?.id,
      to?.params?.convId,
      this.getCurrentConv,
    ].find((val) => {
      if (val === undefined || val === null) return false;
      const str = String(val).trim();
      return str !== "" && str !== "undefined" && str !== "null";
    });

    if (nextId) {
      const roomIdStr = String(nextId);
      this.messages = [];
      this.pinned = [];
      this.users = [];
      this.writers = [];
      this.loadRoomData(roomIdStr);
      this.connect(roomIdStr);
    }

    if (typeof next === "function") next();
  },
  unmounted() {
    this.disconnect();
  },
  methods: {
    getWritersAsText() {
      if (this.writers.length === 0) return "";
      if (this.writers.length === 1) return `${this.writers[0]} est en train d'écrire...`;
      if (this.writers.length > 4) return "Plusieurs personnes sont en train d'écrire";
      let res = "";
      this.writers.forEach((elt) => {
        res +=
          elt === this.writers[this.writers.length - 1]
            ? `et ${elt}`
            : `${elt}${elt === this.writers[this.writers.length - 2] ? "" : ","} `;
      });
      return `${res} sont en train d'écrire...`;
    },
    actionInput(event) {
      if (
        event.keyCode === 13 &&
        document.querySelector(".conv-input > div > input").value !== ""
      ) {
        this.send();
        this.writers.pop(this.getUser.username);
      } else if (event.keyCode !== 13) {
        this.writing();
        const inputContent = document.querySelector(".conv-input > div > input");
        inputContent.value = this.displayMessage(inputContent.value, false, true, false);
      }
    },
    getUserOfRoom(roomId = this.resolvedRoomId) {
      if (!roomId) return;
      axios
        .get(`/api/rooms/findUserOfRoom?room_id=${encodeURIComponent(roomId)}`)
        .then((response) => {
          this.users = response.data;
        })
        .catch(() => {});
    },
    writing(roomId = this.resolvedRoomId) {
      const username = this.getUser?.username;
      if (!roomId || !username || !stompClient?.connected) return;

      if (!this.writers.includes(username)) {
        stompClient.send(
          `/conversations/rooms/${roomId}`,
          {},
          JSON.stringify({
            sender: username,
            type: "WRITING",
          })
        );
      }
    },
    loadRoomData(roomId) {
      if (!roomId) return;
      const encoded = encodeURIComponent(roomId);

      this.getMessagesFromJSON(roomId);
      this.getUserOfRoom(roomId);

      axios
        .get(`/api/rooms/findAdminOfRoom?room_id=${encoded}`)
        .then((response) => {
          this.roomAdminID = response.data?.id ?? null;
        })
        .catch(() => {
          this.roomAdminID = null;
        });
    },
    connect() {
      const roomId = this.resolvedRoomId;
      if (!roomId) return;

      const ws = new SockJS("/ws");
      stompClient = Stomp.over(ws);
      stompClient.debug = null;

      stompClient.connect(
        {},
        () => {
          stompClient.subscribe(
            `/conversations/rooms/${encodeURIComponent(roomId)}`,
            (sdkEvent) => {
              this.onMessageReceived(sdkEvent);
            }
          );
        },
        this.errorCallBack
      );
    },
    disconnect() {
      if (stompClient !== null) {
        stompClient.disconnect();
      }
    },
    errorCallBack() {
      setTimeout(() => {
        this.connect();
      }, 5000);
    },
    onMessageReceived(payload) {
      let message = JSON.parse(payload.body);

      if (message.sender !== this.getUser.username) {
        if (message.type === "MESSAGE") {
          this.messages.unshift({
            convUUID: message.convUUID,
            message_id: message.message_id,
            content: message.content,
            sender: message.sender,
            message_date: message.message_date,
            pinned: message.pinned,
            edited: false,
          });
        } else if (message.type === "WRITING") {
          if (!this.writers.includes(message.sender)) {
            this.writers.push(message.sender);
            setTimeout(() => {
              this.writers.pop(message.sender);
            }, 5000);
          }
        } else if (message.type === "PINNED") {
          this.messages.forEach((elt) => {
            if (elt.message_id === message.message_id && !this.pinned.includes(elt))
              this.pinned.push(elt);
          });
        } else if (message.type === "UNPINNED") {
          this.pinned = this.pinned.filter(
            (elt) => elt.message_id !== message.message_id
          );
        } else if (message.type === "DELETED") {
          this.messages = this.messages.filter(
            (elt) => elt.message_id !== message.message_id
          );
          this.pinned = this.pinned.filter(
            (elt) => elt.message_id !== message.message_id
          );
        } else if (message.type === "EDITED") {
          this.messages.forEach((elt) => {
            if (elt.message_id === message.message_id) {
              elt.content = message.content;
              elt.edited = true;
            }
          });
          this.pinned.forEach((elt) => {
            if (elt.message_id === message.message_id) {
              elt.content = message.content;
              elt.edited = true;
            }
          });
        } else if (message.type === "USERS_ADDED") {
          message.users.forEach((user) => {
            if (this.containUsername(user)) {
              axios.get(`/api/users/findByUserName?username=${user}`).then((response) => {
                this.users.push(response.data);
              });
            }
          });
          setTimeout(() => {
            this.getUserOfRoom();
          }, 500);
          this.showAddUser = false;
        } else if (message.type === "USER_REMOVED") {
          this.users = this.users.filter((elt) => elt.id !== message.user_id);
          setTimeout(() => {
            this.getUserOfRoom();
          }, 500);
          if (message.user_id === this.getUser.id) location.replace("/messages");
        } else if (message.type === "CHANGE_ADMIN") {
          this.roomAdminID = message.user_id;
        }
      }
    },
    send(roomId = this.resolvedRoomId) {
      const messageContent = document.querySelector(".conv-input > div > input");
      const content = messageContent?.value?.trim();
      const sender = this.getUser?.username;

      if (!roomId || !messageContent || !content || !sender) return;

      axios
        .post(`/api/messages/sendMessage?room_uuid=${encodeURIComponent(roomId)}`, {
          conv_uuid: roomId,
          content: messageContent.value,
          sender,
          message_date: Date.now(),
        })
        .then((response) => {
          this.messages.unshift(response.data);
          if (stompClient?.connected) {
            stompClient.send(
              `/conversations/rooms/${roomId}`,
              {},
              JSON.stringify(response.data)
            );
          }
          messageContent.value = "";
        })
        .catch(() => {});
    },
    getMessagesFromJSON(roomId = this.resolvedRoomId) {
      if (!roomId) return;

      axios
        .get(`/api/messages?room_uuid=${encodeURIComponent(roomId)}`)
        .then((response) => {
          const list = Array.isArray(response.data) ? [...response.data] : [];
          this.messages = list.sort((a, b) => b.message_date - a.message_date);
          this.pinned = this.messages.filter((elt) => elt.pinned === true);
        })
        .catch(() => {
          this.messages = [];
          this.pinned = [];
        });
    },
    switchPinDisplay() {
      this.showPinned = !this.showPinned;
    },
    unpinMessage(messageID, roomId = this.resolvedRoomId) {
      if (!messageID) return;

      axios
        .put(`/api/messages/unpinMessage?message_id=${encodeURIComponent(messageID)}`)
        .then(() => {
          this.pinned = this.pinned.filter((elt) => elt.message_id !== messageID);

          if (roomId && stompClient?.connected) {
            stompClient.send(
              `/conversations/rooms/${roomId}`,
              {},
              JSON.stringify({
                message_id: messageID,
                type: "UNPINNED",
              })
            );
          }
        })
        .catch(() => {});
    },
    pinnedMessage(messageID, roomId = this.resolvedRoomId) {
      if (!roomId || !messageID) return;

      this.messages.forEach((elt) => {
        if (elt.message_id === messageID && !this.pinned.includes(elt)) {
          if (stompClient?.connected) {
            stompClient.send(
              `/conversations/rooms/${roomId}`,
              {},
              JSON.stringify({
                message_id: messageID,
                type: "PINNED",
              })
            );
          }
          this.pinned.push(elt);
        }
      });
    },
    deletedMessage(messageID, roomId = this.resolvedRoomId) {
      if (!roomId || !messageID || !stompClient?.connected) return;
      stompClient.send(
        `/conversations/rooms/${roomId}`,
        {},
        JSON.stringify({
          message_id: messageID,
          type: "DELETED",
        })
      );
    },
    editedMessage(messageID, content, roomId = this.resolvedRoomId) {
      if (!roomId || !messageID || !stompClient?.connected) return;
      stompClient.send(
        `/conversations/rooms/${roomId}`,
        {},
        JSON.stringify({
          message_id: messageID,
          content,
          type: "EDITED",
        })
      );
    },
    async addUsers(users, roomId = this.resolvedRoomId) {
      if (!roomId || !Array.isArray(users)) return;

      for (const user of users) {
        if (this.containUsername(user)) {
          try {
            const response = await axios.get(
              `/api/users/findByUserName?username=${encodeURIComponent(user)}`
            );
            const userId = response.data?.id;
            if (userId !== undefined && userId !== null) {
              await axios.post(
                `/api/rooms/addNewMember?room_id=${encodeURIComponent(
                  roomId
                )}&user_id=${encodeURIComponent(userId)}`
              );
            }
          } catch (_) {
            // Ignored
          }
        }
      }

      if (stompClient?.connected) {
        stompClient.send(
          `/conversations/rooms/${roomId}`,
          {},
          JSON.stringify({
            users,
            type: "USERS_ADDED",
          })
        );
      }
    },
    removerUser(user_id, roomId = this.resolvedRoomId) {
      if (!roomId || user_id === undefined || user_id === null) return;

      axios
        .delete(
          `/api/rooms/removeMember?room_id=${encodeURIComponent(
            roomId
          )}&user_id=${encodeURIComponent(user_id)}`
        )
        .then(() => {
          if (stompClient?.connected) {
            stompClient.send(
              `/conversations/rooms/${roomId}`,
              {},
              JSON.stringify({
                user_id,
                type: "USER_REMOVED",
              })
            );
          }
        })
        .catch(() => {});
    },
    promoteAdmin(user_id, roomId = this.resolvedRoomId) {
      if (!roomId || user_id === undefined || user_id === null) return;

      axios
        .put(
          `/api/rooms/changeAdmin?room_id=${encodeURIComponent(
            roomId
          )}&admin=${encodeURIComponent(user_id)}`
        )
        .then(() => {
          if (stompClient?.connected) {
            stompClient.send(
              `/conversations/rooms/${roomId}`,
              {},
              JSON.stringify({
                user_id,
                type: "CHANGE_ADMIN",
              })
            );
          }
        })
        .catch(() => {});
    },

    uploadImage(roomId = this.resolvedRoomId) {
      const file = this.$refs?.uploadImage?.files?.[0];
      const sender = this.getUser?.username;
      if (!roomId || !file || !sender) return;

      const temp = new FormData();
      temp.append("file", file);

      axios({
         url: `/api/uploadfile/uploadImageInChat?room_id=${encodeURIComponent(roomId)}`,
         method: "POST",
         data: temp,
         headers: {
            Accept: "application/json",
            "Content-type": "multipart/form-data",
         },
      })
         .then((response) => {
            if (
            response.data !==
               "L'extension n'est pas un fichier jpg ou png, il ne peut donc pas être upload" &&
            response.data !== "Erreur lors du téléchargement de l'image !"
            ) {
            return axios
               .post(`/api/messages/sendMessage?room_uuid=${encodeURIComponent(roomId)}`, {
                  conv_uuid: roomId,
                  content: `![Image de ${sender}](${response.data})`,
                  sender,
                  message_date: Date.now(),
               })
               .then((msgResponse) => {
                  this.messages.unshift(msgResponse.data);
                  if (stompClient?.connected) {
                  stompClient.send(
                     `/conversations/rooms/${roomId}`,
                     {},
                     JSON.stringify(msgResponse.data)
                  );
                  }
               });
            }
         })
         .catch(() => {});
      },

    filterEmoji(content) {
      // Regex to match with the emoji string encode ( ':xxxxx_xxx_xxx_xxx:' where '_' is optionnal )
      const regex = ":[a-zA-Z0-9]+(?:_[a-zA-Z0-9]+)*:";
      const emoji = [...content.matchAll(regex)];
      if (emoji && emoji.length > 0) {
        emoji.forEach((elt) => {
          if (emojis[elt[0].replaceAll(":", "")])
            content = content.replace(elt[0], emojis[elt[0].replaceAll(":", "")]);
        });
      }
      return content;
    },
    filterMarkdown(content) {
      return marked(content);
    },
    filterPing(content) {
      if (content.includes(`@${this.getUser.username}`)) {
        this.mention = true;
        return content.replaceAll(`@${this.getUser.username}`, `@${this.getUser.name}`);
      }
      return content;
    },
    displayMessage(content, mardkdown, emojis, ping) {
      if (ping) content = this.filterPing(content);
      if (emojis) content = this.filterEmoji(content);
      if (mardkdown) content = this.filterMarkdown(content);
      return content;
    },

    insertEmoji(emoji) {
      document.querySelector(".conv-input > div > input").value += emoji;
    },

    containUsername(username) {
      let bool = false;
      this.getFriends.forEach((elt) => {
        if (elt.username === username) bool = true;
      });
      return bool;
    },
  },
  computed: {
    ...mapGetters(["getColors", "getCurrentConv", "getUser", "getFriends"]),
    resolvedRoomId() {
      const candidates = [
        this.$route?.params?.room_id,
        this.$route?.params?.roomId,
        this.$route?.params?.id,
        this.$route?.params?.convId,
        this.getCurrentConv,
      ];
      const found = candidates.find(
        (val) =>
          val !== undefined &&
          val !== null &&
          String(val).trim() !== "" &&
          val !== "undefined"
      );
      return found ? String(found) : "";
    },
  },
};
</script>

<style scoped>
button {
  background: none;
  border: none;
  outline: none;
  cursor: pointer;
}

.ChatContent {
  width: 100%;
  height: 100%;

  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
}

.conv-info {
  width: 100%;
  height: 80px;
  background-color: #18161f;

  display: flex;
  justify-content: space-between;
  align-items: center;
}

.conv-info > div {
  position: relative;
  display: flex;
  flex-direction: row;
  align-items: center;
  justify-content: space-between;
  margin: auto;

  width: 95%;
  height: 60px;
}

.top-right-buttons {
  position: relative;
  display: flex;
  align-items: center;
  justify-content: space-between;

  height: 40px;
  width: 100px;
}

.conv-input {
  height: 100px;
  width: 100%;

  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
}

.conv-input > div {
  width: 90%;
  height: 46px;
  background-color: #f4f4f4;
  border-radius: 100px;

  display: flex;
  align-items: center;
  justify-content: space-between;

  padding-left: 15px;
  padding-right: 4px;
}

.conv-input > span {
  color: #f4f4f4;
  font-size: 12px;
  width: 90%;
  padding-left: 15px;
  height: 20px;
  margin-bottom: 5px;
}

.conv-messages {
  height: calc(100% - 180px);
  width: 95%;
  align-self: center;
  color: #f4f4f4;

  display: flex;
  flex-direction: column-reverse;

  overflow-y: auto;
  overflow-x: hidden;
  padding-right: 8px;
}

.right-side-input {
  position: relative;
  display: flex;
  flex-direction: row;
  align-items: center;
  justify-content: space-between;

  height: 44px;
  width: 90px;
}

.submit-file {
  background-color: #454150;
  height: 38px;
  width: 38px;
  color: #f4f4f4;
  font-size: 30px;
  font-weight: 600;

  display: flex;
  align-items: center;
  justify-content: center;

  border-radius: 50%;
}

.submit-file:hover {
  background-color: #e85c5c;
  color: #f4f4f4;
}

.conv-input > div > input {
  outline: none;
  border: none;
  background: none;

  max-width: calc(100% - 100px);
  width: 1000px;
  height: 35px;
  font-size: 15px;
  color: #454150;
}

.conv-input > div > input::placeholder {
  font-size: 15px;
  color: #909090;
}

.pinned-message {
  animation: appear-opacity ease-in-out 0.5s;

  position: absolute;

  z-index: 500;

  padding: 10px 10px 0 10px;
  border-radius: 12px;
  right: 70px;
  top: 70px;
  min-width: 350px;
  background-color: #909090;
}

.pinned-message > div {
  position: relative;
  width: 100%;

  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: flex-start;
}

.pinned-message > div::before {
  content: "";
  position: absolute;
  right: 0;
  top: 0;
  width: 13px;
  height: 13px;
  background-color: #909090;
  transform: rotate(45deg) translateY(-9px) translateX(-15px);
}

.pinned-message-content {
  position: relative;
  padding: 10px;
  margin-bottom: 10px;
  width: 100%;
  background-color: #c4c4c4;
  color: #454150;
  border-radius: 12px;
}

#pin > img {
  width: 20px;
  height: 20px;
}

#pin {
  outline: none;
  background: none;
  border: none;

  cursor: pointer;
}

#pin:hover {
  transform: scale(1.1) rotate(-10deg);
}

.unpin-message {
  position: absolute;
  right: 5px;
  top: 5px;
  height: 20px;
  width: 20px;
  border-radius: 29px;
  background-color: #454150;
  color: #f4f4f4;
  cursor: pointer;
}

.unpin-message:hover {
  transform: scale(1.1);
}

.emojiPicker {
  position: absolute;
  top: -10px;
  left: 32px;
  transform: translateX(-100%) translateY(-100%);
}

.user-list {
  padding: 20px;
  width: 100%;
  height: 100%;

  display: flex;
  align-items: flex-start;
  justify-content: flex-start;
  flex-direction: column;
}

.user {
  position: relative;
  width: 100%;
  height: 40px;
  background-color: #8f8f8f;
  border-radius: 12px;

  display: flex;
  align-items: center;
  justify-content: flex-start;
  padding-left: 15px;

  color: #f4f4f4;
  font-size: 18px;
  font-weight: 600;
  margin-bottom: 10px;
}

.user > div {
  position: absolute;
  right: 20px;

  display: flex;
  flex-direction: row;
  align-items: center;
  justify-content: space-between;
}

.user > div > button {
  font-size: 18px;
  width: 22px;
  height: 22px;
  font-weight: 600;
  color: #f4f4f4;
}

@keyframes appear-opacity {
  from {
    /* transform: translateX(100%); */
    opacity: 0;
  }
  to {
    /* transform: translateX(0); */
    opacity: 1;
  }
}
</style>

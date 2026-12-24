<template>
   <div class="StudentView">
      <div class="stream">
         <video
            ref="remoteVideo"
            class="video-content"
            v-if="stream"
            :srcObject.prop="stream"
            autoplay
            muted
            playsinline
         />
         <div class="video-content no-stream" v-else>
            Le stream n'as pas commencé
         </div>
      </div>

      <div class="mini-chat">
         <MiniChat ref="mini-chat" :room_id="stream_id ? stream_id : 'DEFAULT'"/>
      </div>
   </div>
</template>

<script>
import firebase from 'firebase/app';
import 'firebase/firestore';
import SockJS from "sockjs-client";
import Stomp from "stompjs";
import {mapGetters} from "vuex";
import MiniChat from "@/components/rtc/MiniChat";

const firebaseConfig = {
  apiKey: "AIzaSyBqT7BqNlBg-SDcZQa3e7iqQIskRgNm-II",
  authDomain: "discoodle.firebaseapp.com",
  projectId: "discoodle",
  storageBucket: "discoodle.firebasestorage.app",
  messagingSenderId: "986127538751",
  appId: "1:986127538751:web:7a4f1124ec0261e401368a",
  measurementId: "G-0QYB1DS6TH"
};

if (!firebase.apps.length) {
   firebase.initializeApp(firebaseConfig);
}

const firestore = firebase.firestore();

let stompClient = null;

export default {
   name: "StudentView",
   components: {MiniChat},

   props: {
      rights: null
   },

   computed: {
      ...mapGetters(['getUser', 'getGroup']),
      resolvedGroupId() {
         return this.getGroup?.groups_id ?? this.$route.params.id ?? null;
      }
   },

   data() {
      return {
         peer_connection: null,
         servers: {
            iceServers: [
               {
                  urls: ['stun:stun1.l.google.com:19302', 'stun:stun2.l.google.com:19302'],
               },
            ],
            iceCandidatePoolSize: 10,
         },
         stream: null,
         joinedStream: false,
         stream_id: null,
         unsubscribeOfferCandidates: null,
         streamingPollTimer: null,
         isDestroyed: false
      }
   },

   created() {
      this._playPromise = null;
   },

   methods: {
      async safePlayVideo(videoEl, stream) {
         if (!videoEl || !stream || this.isDestroyed) return;

         if (videoEl.srcObject !== stream) {
            videoEl.srcObject = stream;
         }
         videoEl.muted = true;

         if (this._playPromise) {
            return this._playPromise;
         }

         this._playPromise = videoEl.play()
            .catch((err) => {
               if (err?.name !== "AbortError" && err?.name !== "NotAllowedError") {
                  console.warn("[RTC] video.play():", err);
               }
            })
            .finally(() => {
               this._playPromise = null;
            });

         return this._playPromise;
      },

      connect() {
         const groupId = this.resolvedGroupId;
         if (!groupId || this.isDestroyed) {
            return;
         }

         if (stompClient && stompClient.connected) {
            return;
         }

         const ws = new SockJS("/ws");
         const client = Stomp.over(ws);
         client.debug = null;
         stompClient = client;

         client.connect(
            {},
            () => {
               if (this.isDestroyed || stompClient !== client) {
                  return;
               }

               client.subscribe(`/conversations/stream_chat/${groupId}`, (sdkEvent) => {
                  this.onMessageReceived(sdkEvent);
               });

               const userId = this.getUser?.id;
               if (userId != null && !this.joinedStream) {
                  this.send({
                     type: "IS_STREAMING",
                     user_id: userId,
                  });
               }
            },
            (err) => {
               if (stompClient === client) {
                  stompClient = null;
               }
               this.errorCallBack(err);
            }
         );
      },

      errorCallBack() {
         if (this.isDestroyed) return;
         setTimeout(() => {
            if (!this.isDestroyed) {
               this.connect();
            }
         }, 5000);
      },

      disconnect() {
         try {
            if (stompClient && stompClient.connected) {
               stompClient.disconnect(() => {});
            }
         } catch (e) {
            // ignore si déjà fermé ou non établi
         } finally {
            stompClient = null;
         }
      },

      cleanupPeerConnection() {
         if (this.unsubscribeOfferCandidates) {
            this.unsubscribeOfferCandidates();
            this.unsubscribeOfferCandidates = null;
         }
         if (this.peer_connection) {
            this.peer_connection.close();
            this.peer_connection = null;
         }
      },

      onMessageReceived(payload) {
         const obj = JSON.parse(payload.body);
         console.log("[STUDENT WS]", obj);

         if (obj.info === "STREAM_STARTED" && obj.callID) {
            if (this.stream_id !== obj.callID || !this.joinedStream) {
               this.joinedStream = true;
               this.joinStream(obj.callID);
            }
         } else if (obj.info === "STREAM_STOPPED") {
            this.stream = null;
            this.joinedStream = false;
            this.stream_id = null;
            this.cleanupPeerConnection();
         }
      },

      send(info) {
         const groupId = this.resolvedGroupId;
         if (!groupId || !stompClient || !stompClient.connected) {
            return;
         }
         stompClient.send(`/conversations/stream_chat/${groupId}`, {}, JSON.stringify({
            info: info.type,
            user_id: info.user_id
         }));
      },

      initPeerConnection() {
         this.cleanupPeerConnection();
         this.peer_connection = new RTCPeerConnection(this.servers);

         this.peer_connection.oniceconnectionstatechange = () => {
            console.log("[RTC] ICE state:", this.peer_connection?.iceConnectionState);
         };

         this.peer_connection.onconnectionstatechange = () => {
            console.log("[RTC] PC state:", this.peer_connection?.connectionState);
         };

         this.peer_connection.ontrack = (event) => {
            console.log("[RTC] ONTRACK:", event.track?.kind, event.track?.readyState, event.streams?.length);

            const incomingTracks = event.streams && event.streams[0]
               ? event.streams[0].getTracks()
               : (event.track ? [event.track] : []);

            const currentTracks = this.stream ? this.stream.getTracks() : [];
            const activeTracks = currentTracks.filter((t) => t.readyState === "live");

            incomingTracks.forEach((track) => {
               if (track.readyState !== "live") return;
               const sameKindIdx = activeTracks.findIndex((t) => t.kind === track.kind);
               if (sameKindIdx !== -1) {
                  activeTracks[sameKindIdx] = track;
               } else if (!activeTracks.some((t) => t.id === track.id)) {
                  activeTracks.push(track);
               }
            });

            if (activeTracks.length === 0) return;

            const nextStream = new MediaStream(activeTracks);
            this.stream = nextStream;

            this.$nextTick(() => {
               const videoEl = this.$refs.remoteVideo || this.$el?.querySelector("video.video-content");
               this.safePlayVideo(videoEl, nextStream);
            });
         };
      },

      async joinStream(id) {
         if (!id || !this.joinedStream || this.isDestroyed) {
            return;
         }

         const callId = id;
         this.stream_id = id;

         if (!this.peer_connection || this.peer_connection.signalingState === 'closed') {
            this.initPeerConnection();
         }

         const callDoc = firestore.collection('calls').doc(callId);
         const answerCandidates = callDoc.collection('answerCandidates');
         const offerCandidates = callDoc.collection('offerCandidates');

         this.peer_connection.onicecandidate = (event) => {
            if (event.candidate) {
               answerCandidates.add(event.candidate.toJSON());
            }
         };

         const callSnap = await callDoc.get();
         const callData = callSnap.exists ? callSnap.data() : null;

         if (!callData || !callData.offer) {
            setTimeout(() => {
               if (!this.isDestroyed && this.joinedStream && this.stream_id === callId) {
                  this.joinStream(callId);
               }
            }, 2000);
            return;
         }

         if (!this.peer_connection.currentRemoteDescription) {
            await this.peer_connection.setRemoteDescription(new RTCSessionDescription(callData.offer));
         }

         if (!this.peer_connection.currentLocalDescription) {
            const answerDescription = await this.peer_connection.createAnswer();
            await this.peer_connection.setLocalDescription(answerDescription);

            const answer = {
               type: answerDescription.type,
               sdp: answerDescription.sdp,
            };

            await callDoc.update({ answer });
         }

         if (!this.unsubscribeOfferCandidates) {
            this.unsubscribeOfferCandidates = offerCandidates.onSnapshot((snapshot) => {
               snapshot.docChanges().forEach((change) => {
                  if (change.type === 'added') {
                     const data = change.doc.data();
                     this.peer_connection?.addIceCandidate(new RTCIceCandidate(data)).catch(() => {});
                  }
               });
            });
         }
      }
   },

   mounted() {
      this.isDestroyed = false;
      this.initPeerConnection();
      this.connect();

      const askStreamingStatus = () => {
         if (this.joinedStream || this.isDestroyed) {
            clearInterval(this.streamingPollTimer);
            this.streamingPollTimer = null;
            return;
         }
         const userId = this.getUser?.id;
         if (userId != null) {
            this.send({
               type: "IS_STREAMING",
               user_id: userId
            });
         }
      };

      setTimeout(askStreamingStatus, 1000);
      this.streamingPollTimer = setInterval(askStreamingStatus, 3000);
   },

   unmounted() {
      this.isDestroyed = true;
      if (this.streamingPollTimer) {
         clearInterval(this.streamingPollTimer);
         this.streamingPollTimer = null;
      }
      this.disconnect();
      this.cleanupPeerConnection();
   }
};
</script>

<style scoped>
.StudentView {
   width: 100%;
   height: 100%;

   display: flex;
   align-items: center;
   justify-content: space-between;
}

.stream {
   height: 100%;
   width: 65%;

   display: flex;
   flex-direction: column;
   align-items: center;
   justify-content: space-evenly;
}

.no-stream {
   --prim: #2d2d2d;
   --second: #212432;
   animation: 4s ease-in-out 1s infinite running changeColor;
   background-color: #2d2d2d;
   color: #F4F4F4;
   font-weight: 600;
   font-size: 18px;
   height: 400px;

   display: flex;
   align-items: center;
   justify-content: center;
}

.video-content {
   width: 100%;
   height: 350px;
   max-height: 350px;
   border-radius: 5px;
}

.mini-chat {
   height: 100%;
   width: 30%;
}

@keyframes changeColor {
   0% {
      background-color: var(--prim);
   }
   50% {
      background-color: var(--second);
   }
   100% {
      background-color: var(--prim);
   }
}
</style>
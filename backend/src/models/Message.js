import mongoose from 'mongoose';

const encryptedPayloadSchema = new mongoose.Schema(
  {
    ciphertext: { type: String, required: true },
    iv: { type: String, required: true },
    authTag: { type: String, default: '' },
    senderPublicKey: { type: String, default: '' },
    keyVersion: { type: Number, default: 1 },
    algorithm: { type: String, default: 'ECDH-P256-HKDF-SHA256-AES256GCM' },
  },
  { _id: false }
);

const messageSchema = new mongoose.Schema(
  {
    conversationId: {
      type: mongoose.Schema.Types.ObjectId,
      ref: 'Conversation',
      required: true,
      index: true,
    },
    senderId: {
      type: mongoose.Schema.Types.ObjectId,
      ref: 'User',
      required: true,
      index: true,
    },
    clientMessageId: {
      type: String,
      trim: true,
      maxlength: 100,
    },
    messageType: {
      type: String,
      enum: ['text', 'image', 'video', 'document', 'voice', 'system'],
      default: 'text',
    },
    // Stores ciphertext only for E2EE private chats (never plaintext on server).
    encryptedContent: {
      type: encryptedPayloadSchema,
      default: null,
    },
    // Group messages or system notices when multi-recipient group key isn't active
    groupText: {
      type: String,
      maxlength: 4000,
      default: '',
    },
    mediaUrl: {
      type: String,
      default: '',
    },
    mediaPublicId: {
      type: String,
      default: '',
    },
    mediaMimeType: {
      type: String,
      default: '',
    },
    mediaSize: {
      type: Number,
      default: 0,
    },
    mediaDurationMs: {
      type: Number,
      default: 0,
    },
    fileName: {
      type: String,
      default: '',
      maxlength: 255,
    },
    replyTo: {
      type: mongoose.Schema.Types.ObjectId,
      ref: 'Message',
      default: null,
    },
    forwardedFrom: {
      type: mongoose.Schema.Types.ObjectId,
      ref: 'Message',
      default: null,
    },
    reactions: [
      {
        userId: { type: mongoose.Schema.Types.ObjectId, ref: 'User', required: true },
        emoji: { type: String, required: true, maxlength: 16 },
        createdAt: { type: Date, default: Date.now },
      },
    ],
    deliveredTo: [
      {
        userId: { type: mongoose.Schema.Types.ObjectId, ref: 'User', required: true },
        deliveredAt: { type: Date, default: Date.now },
      },
    ],
    seenBy: [
      {
        userId: { type: mongoose.Schema.Types.ObjectId, ref: 'User', required: true },
        seenAt: { type: Date, default: Date.now },
      },
    ],
    editedAt: {
      type: Date,
      default: null,
    },
    deletedForAll: {
      type: Boolean,
      default: false,
    },
    deletedFor: [
      {
        type: mongoose.Schema.Types.ObjectId,
        ref: 'User',
      },
    ],
  },
  { timestamps: true }
);

messageSchema.index({ conversationId: 1, createdAt: -1 });
messageSchema.index({ conversationId: 1, senderId: 1, clientMessageId: 1 }, { unique: true, sparse: true });

export const Message = mongoose.model('Message', messageSchema);

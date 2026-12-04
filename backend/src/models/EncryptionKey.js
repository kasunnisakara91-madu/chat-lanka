import mongoose from 'mongoose';

const encryptionKeySchema = new mongoose.Schema(
  {
    userId: {
      type: mongoose.Schema.Types.ObjectId,
      ref: 'User',
      required: true,
      index: true,
    },
    deviceId: {
      type: String,
      required: true,
      trim: true,
      maxlength: 128,
    },
    algorithm: {
      type: String,
      default: 'ECDH-P256-HKDF-SHA256-AES256GCM',
    },
    identityPublicKey: {
      type: String,
      required: true,
    },
    keyVersion: {
      type: Number,
      default: 1,
    },
  },
  { timestamps: true }
);

encryptionKeySchema.index({ userId: 1, deviceId: 1 }, { unique: true });

export const EncryptionKey = mongoose.model('EncryptionKey', encryptionKeySchema);

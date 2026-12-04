import mongoose from 'mongoose';

const deviceSchema = new mongoose.Schema(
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
    deviceName: {
      type: String,
      default: 'Android Device',
      maxlength: 100,
    },
    platform: {
      type: String,
      enum: ['android', 'web', 'other'],
      default: 'android',
    },
    pushToken: {
      type: String,
      default: '',
    },
    pushProvider: {
      type: String,
      enum: ['fcm_transport', 'ntfy', 'polling'],
      default: 'polling',
    },
    lastActiveAt: {
      type: Date,
      default: Date.now,
    },
  },
  { timestamps: true }
);

deviceSchema.index({ userId: 1, deviceId: 1 }, { unique: true });

export const Device = mongoose.model('Device', deviceSchema);

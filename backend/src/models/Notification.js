import mongoose from 'mongoose';

const notificationSchema = new mongoose.Schema(
  {
    userId: {
      type: mongoose.Schema.Types.ObjectId,
      ref: 'User',
      required: true,
      index: true,
    },
    type: {
      type: String,
      enum: ['message', 'group_message', 'incoming_call', 'missed_call', 'status'],
      required: true,
    },
    title: {
      type: String,
      required: true,
      maxlength: 120,
    },
    // Sanitized preview only; never stores decrypted E2EE message bodies.
    bodyPreview: {
      type: String,
      default: '',
      maxlength: 200,
    },
    referenceId: {
      type: String,
      default: '',
    },
    isRead: {
      type: Boolean,
      default: false,
      index: true,
    },
  },
  { timestamps: true }
);

notificationSchema.index({ userId: 1, createdAt: -1 });

export const Notification = mongoose.model('Notification', notificationSchema);

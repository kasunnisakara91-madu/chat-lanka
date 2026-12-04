import mongoose from 'mongoose';

const statusSchema = new mongoose.Schema(
  {
    userId: {
      type: mongoose.Schema.Types.ObjectId,
      ref: 'User',
      required: true,
      index: true,
    },
    type: {
      type: String,
      enum: ['text', 'image', 'video'],
      required: true,
    },
    textContent: {
      type: String,
      maxlength: 700,
      default: '',
    },
    backgroundColor: {
      type: String,
      default: '#0D2038',
      maxlength: 16,
    },
    mediaUrl: {
      type: String,
      default: '',
    },
    mediaPublicId: {
      type: String,
      default: '',
    },
    caption: {
      type: String,
      maxlength: 300,
      default: '',
    },
    privacy: {
      type: String,
      enum: ['contacts', 'all', 'exclude'],
      default: 'contacts',
    },
    excludedUsers: [
      {
        type: mongoose.Schema.Types.ObjectId,
        ref: 'User',
      },
    ],
    viewsCount: {
      type: Number,
      default: 0,
    },
    expiresAt: {
      type: Date,
      required: true,
      default: () => new Date(Date.now() + 24 * 60 * 60 * 1000),
    },
  },
  { timestamps: true }
);

// MongoDB TTL index automatically purges expired 24-hour statuses
statusSchema.index({ expiresAt: 1 }, { expireAfterSeconds: 0 });
statusSchema.index({ userId: 1, createdAt: -1 });

export const Status = mongoose.model('Status', statusSchema);

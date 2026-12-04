import mongoose from 'mongoose';

const statusViewSchema = new mongoose.Schema(
  {
    statusId: {
      type: mongoose.Schema.Types.ObjectId,
      ref: 'Status',
      required: true,
      index: true,
    },
    viewerId: {
      type: mongoose.Schema.Types.ObjectId,
      ref: 'User',
      required: true,
    },
    viewedAt: {
      type: Date,
      default: Date.now,
    },
    expiresAt: {
      type: Date,
      default: () => new Date(Date.now() + 25 * 60 * 60 * 1000),
    },
  },
  { timestamps: true }
);

statusViewSchema.index({ statusId: 1, viewerId: 1 }, { unique: true });
statusViewSchema.index({ expiresAt: 1 }, { expireAfterSeconds: 0 });

export const StatusView = mongoose.model('StatusView', statusViewSchema);

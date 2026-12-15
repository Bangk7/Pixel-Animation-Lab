# Animation export

POST /api/animations/export-gif accepts ordered multipart image frames, fps (1–30, default 8), and loop (boolean, default true). It returns an image/gif attachment. The endpoint accepts at most 120 frames and limits each frame to 10 MB. Frames are centered on a common canvas using nearest-neighbor resampling. It validates image content rather than trusting filenames. This endpoint exports individual frames; it does not yet slice a sprite sheet automatically.

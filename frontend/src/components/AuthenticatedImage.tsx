import { useEffect, useState, type ImgHTMLAttributes } from 'react';
import { api } from '../lib/api';
import { useStore } from '../store/useStore';

type AuthenticatedImageProps = Omit<ImgHTMLAttributes<HTMLImageElement>, 'src'> & {
  src: string;
};

export const AuthenticatedImage = ({ src, ...props }: AuthenticatedImageProps) => {
  const token = useStore((state) => state.token);
  const [objectUrl, setObjectUrl] = useState<string | null>(null);
  const isPrivateUpload = src.startsWith('/api/files/');

  useEffect(() => {
    if (!isPrivateUpload) {
      setObjectUrl(null);
      return;
    }

    let active = true;
    let loadedUrl: string | null = null;
    setObjectUrl(null);
    api.files.loadImage(src)
      .then((blob) => {
        loadedUrl = URL.createObjectURL(blob);
        if (active) setObjectUrl(loadedUrl);
      })
      .catch(() => {
        if (active) setObjectUrl(null);
      });

    return () => {
      active = false;
      if (loadedUrl) URL.revokeObjectURL(loadedUrl);
    };
  }, [isPrivateUpload, src, token]);

  return <img {...props} src={isPrivateUpload ? objectUrl ?? undefined : src} />;
};

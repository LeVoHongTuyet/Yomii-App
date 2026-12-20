import { useState } from 'react';
import { FlatList, Image, Text } from 'react-native';

// Mỗi ảnh có tỉ lệ riêng, biết được sau khi tải xong
function Page({ url }) {
  const [ratio, setRatio] = useState(2 / 3);
  return (
    <Image
      source={{ uri: url }}
      style={{ width: '100%', aspectRatio: ratio }}
      resizeMode="contain"
      onLoad={({ nativeEvent }) => setRatio(nativeEvent.source.width / nativeEvent.source.height)}
    />
  );
}

// Đọc truyện tranh: cuộn dọc từng trang ảnh
export default function ComicReader({ pages, scrollProps }) {
  return (
    <FlatList
      {...scrollProps}
      className="flex-1 bg-black"
      data={pages}
      keyExtractor={(page) => String(page.number)}
      renderItem={({ item }) => <Page url={item.imageUrl} />}
      ListEmptyComponent={<Text className="mt-10 text-center text-neutral-400">Chương này chưa có ảnh.</Text>}
    />
  );
}

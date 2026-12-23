// Offline Map: xuất hình học của một ô z/x/y từ các file .mwm đã tải, để Kotlin vẽ thành PNG.
// prepare.sh chép file này vào lõi CoMaps và thêm vào target organicmaps.
#include "app/organicmaps/sdk/Framework.hpp"

#include "indexer/classificator.hpp"
#include "indexer/data_source.hpp"
#include "indexer/feature.hpp"
#include "indexer/scales.hpp"

#include "i18n/localisation.hpp"

#include "geometry/rect2d.hpp"

#include <algorithm>
#include <cstdint>
#include <cstring>
#include <exception>
#include <string>
#include <vector>

namespace
{
double constexpr kTilePx = 512.0;
// Lề truy vấn (tỉ lệ cạnh ô) để nét dày và nhãn ở mép ô không bị cụt.
double constexpr kBuffer = 0.25;
size_t constexpr kMaxBytes = 6 * 1024 * 1024;

// Định dạng (little-endian, khớp TileData.kt): u8 hasCountryData, rồi với mỗi đối tượng:
// u8 geom (0 điểm, 1 đường, 2 tam giác), str types (ngăn bằng ';'), str name, u32 n, n * (f32 x, f32 y).
void PutU32(std::vector<uint8_t> & out, uint32_t v)
{
  for (int i = 0; i < 4; ++i)
    out.push_back(static_cast<uint8_t>(v >> (8 * i)));
}

void PutF32(std::vector<uint8_t> & out, float f)
{
  uint32_t v;
  std::memcpy(&v, &f, sizeof(v));
  PutU32(out, v);
}

void PutStr(std::vector<uint8_t> & out, std::string_view s)
{
  PutU32(out, static_cast<uint32_t>(s.size()));
  out.insert(out.end(), s.begin(), s.end());
}
}  // namespace

extern "C" JNIEXPORT jbyteArray JNICALL Java_app_offlinemap_tiles_TileNative_nativeQuery(JNIEnv * env, jclass,
                                                                                        jint z, jint x, jint y)
{
  if (!g_framework || z < 0 || z > 20 || x < 0 || y < 0 || x >= (1 << z) || y >= (1 << z))
    return nullptr;

  try
  {
    // Mercator của CoMaps là hình vuông [-180, 180] với y hướng Bắc, nên chia ô là phép tuyến tính.
    double const size = 360.0 / (1 << z);
    double const minX = -180.0 + x * size;
    double const maxY = 180.0 - y * size;
    double const pad = size * kBuffer;
    m2::RectD const rect(minX - pad, maxY - size - pad, minX + size + pad, maxY + pad);
    int const scale = std::min(static_cast<int>(z), scales::GetUpperScale());

    std::vector<uint8_t> out(1, 0);

    frm()->GetDataSource().ForEachInRect([&](FeatureType & f)
    {
      if (out.size() > kMaxBytes)
        return;

      std::string types;
      f.ForEachType([&types](uint32_t type)
      {
        if (!types.empty())
          types += ';';
        types += classif().GetReadableObjectName(type);
      });

      auto const geom = f.GetGeomType();
      std::vector<m2::PointD> points;
      auto const add = [&points](m2::PointD const & p) { points.push_back(p); };
      uint8_t code = 0;
      if (geom == feature::GeomType::Area)
      {
        code = 2;
        f.ForEachTriangle([&add](m2::PointD const & a, m2::PointD const & b, m2::PointD const & c)
        {
          add(a);
          add(b);
          add(c);
        }, scale);
      }
      else
      {
        code = geom == feature::GeomType::Line ? 1 : 0;
        f.ForEachPoint(add, scale);
      }
      if (points.empty())
        return;

      if (f.GetID().m_mwmId.GetInfo()->GetType() == MwmInfo::COUNTRY)
        out[0] = 1;

      out.push_back(code);
      PutStr(out, types);
      PutStr(out, f.GetName(localisation::kDefaultNameIndex));
      PutU32(out, static_cast<uint32_t>(points.size()));
      for (auto const & p : points)
      {
        PutF32(out, static_cast<float>((p.x - minX) / size * kTilePx));
        PutF32(out, static_cast<float>((maxY - p.y) / size * kTilePx));
      }
    }, rect, scale);

    jbyteArray const result = env->NewByteArray(static_cast<jsize>(out.size()));
    if (result != nullptr)
      env->SetByteArrayRegion(result, 0, static_cast<jsize>(out.size()), reinterpret_cast<jbyte const *>(out.data()));
    return result;
  }
  catch (std::exception const & e)
  {
    LOG(LWARNING, ("Offline tile failed:", z, x, y, e.what()));
    return nullptr;
  }
}

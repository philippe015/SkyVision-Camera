import fr.skyvision.camera.SkyFilter;
import java.util.Arrays;
public class SkyFilterTest {
 public static void main(String[] args) {
  int[] colors={0xff000000,0xffffffff,0xff427bc8,0xff89bce8,0xff808080,0xffff0000,0xff00ff00,0xff0000ff,0xff123456};
  int[] copy=colors.clone();SkyFilter.apply(copy,3,3,SkyFilter.PRESET,0);if(!Arrays.equals(colors,copy))throw new AssertionError("Intensity zero");
  SkyFilter.apply(copy,3,3,new int[15],100);if(!Arrays.equals(colors,copy))throw new AssertionError("Neutral");
  SkyFilter.apply(copy,3,3,SkyFilter.PRESET,100);if(Arrays.equals(colors,copy))throw new AssertionError("Preset unchanged");
  for(int p:copy)if((p>>>24)!=255)throw new AssertionError("Alpha");
  int[] single={0xffabcdef};SkyFilter.apply(single,1,1,SkyFilter.PRESET,100);
  int[] black=SkyFilter.nv21(new byte[]{16,16,16,16,(byte)128,(byte)128},2,2);for(int p:black)if(p!=0xff000000)throw new AssertionError("NV21 black");
  int[] white=SkyFilter.nv21(new byte[]{(byte)235,(byte)235,(byte)235,(byte)235,(byte)128,(byte)128},2,2);for(int p:white)if(p!=0xffffffff)throw new AssertionError("NV21 white");
  System.out.println("OK: neutral, intensity zero, preset, alpha, single pixel, NV21 black/white");
 }
}

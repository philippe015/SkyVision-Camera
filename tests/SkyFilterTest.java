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
  int[] dark={0xff143b8a},mid={0xff3160b0},light={0xff73b4f8};
  SkyFilter.apply(dark,1,1,SkyFilter.PRESET,100);SkyFilter.apply(mid,1,1,SkyFilter.PRESET,100);SkyFilter.apply(light,1,1,SkyFilter.PRESET,100);
  if((dark[0]&0xffffff)!=0)throw new AssertionError("Reference dark sky must clip to black");
  if((mid[0]&255)<100||((mid[0]>>16)&255)>50)throw new AssertionError("Reference medium sky must remain blue");
  if(((light[0]>>16)&255)<70||(light[0]&255)<180||((light[0]>>8)&255)>50)throw new AssertionError("Reference bright sky must turn magenta");
  int[] invalid=SkyFilter.PRESET.clone();invalid[11]=-90;invalid[12]=-40;invalid[13]=-1;invalid[0]=150;int[] clean=SkyFilter.sanitize(invalid);if(clean[11]!=0||clean[12]!=0||clean[13]!=0||clean[0]!=100)throw new AssertionError("Slider range");
  int[] uniform=new int[81];Arrays.fill(uniform,0xff143b8a);int[] restored=uniform.clone();SkyFilter.apply(restored,9,9,SkyFilter.PRESET,100,70);
  for(int p:restored)if(p!=restored[0])throw new AssertionError("Uniform image must stay uniform");
  if((restored[0]&0xffffff)==0)throw new AssertionError("Detail mode must retain dark sky");
  int[] plain=uniform.clone(),detail=uniform.clone();plain[40]=detail[40]=0xff183e8d;
  SkyFilter.apply(plain,9,9,SkyFilter.PRESET,100,0);SkyFilter.apply(detail,9,9,SkyFilter.PRESET,100,70);
  if(detail[40]==detail[0])throw new AssertionError("Fine contrast must survive");
  int[] neutral=uniform.clone();SkyFilter.apply(neutral,9,9,SkyFilter.PRESET,0,100);if(!Arrays.equals(uniform,neutral))throw new AssertionError("Original with details");
  int[] baseline=colors.clone(),same=colors.clone();SkyFilter.apply(baseline,3,3,SkyFilter.PRESET,100);SkyFilter.apply(same,3,3,SkyFilter.PRESET,100,0);if(!Arrays.equals(baseline,same))throw new AssertionError("Legacy equivalence");
  int[] channels={0xff123456,0xff112233};
  if(SkyFilter.channel(channels[0],2)!=86||SkyFilter.channel(channels[0],3)!=52||SkyFilter.channel(channels[0],4)!=18)throw new AssertionError("RGB channel extraction");
  int[] hist=SkyFilter.histogram(channels,2);if(hist[86]!=1||hist[51]!=1)throw new AssertionError("Histogram");
  int[] uniformChannel=new int[64];Arrays.fill(uniformChannel,0xff203040);SkyFilter.analyze(uniformChannel,2,100);for(int p:uniformChannel)if(p!=0xff404040)throw new AssertionError("Uniform channel stays uniform");
  int[] ramp={0xff202020,0xff404040,0xff606060};SkyFilter.analyze(ramp,1,100);if((ramp[0]&255)>10||(ramp[2]&255)<245)throw new AssertionError("Contrast expansion");
  int[] flatUltra=new int[37*31];Arrays.fill(flatUltra,0xff345678);SkyFilter.ultra(flatUltra,37,31,2,100);for(int p:flatUltra)if(p!=0xff787878)throw new AssertionError("Ultra uniform");
  int[] subtle=new int[33*33];Arrays.fill(subtle,0xff646464);subtle[16*33+16]=0xff686868;
  int[] zeroUltra=subtle.clone();SkyFilter.ultra(zeroUltra,33,33,1,0);if(!Arrays.equals(subtle,zeroUltra))throw new AssertionError("Ultra zero");
  SkyFilter.ultra(subtle,33,33,1,100);if((subtle[16*33+16]&255)<=104)throw new AssertionError("Ultra subtle detail");
  int[] oneUltra={0xffabcdef};SkyFilter.ultra(oneUltra,1,1,2,100);if(oneUltra[0]!=0xffefefef)throw new AssertionError("Ultra single");
  int[] symmetric=new int[41*41];Arrays.fill(symmetric,0xff646464);symmetric[20*41+20]=0xff747474;SkyFilter.ultra(symmetric,41,41,1,100);for(int y=0;y<41;y++)for(int x=0;x<41;x++)if(symmetric[y*41+x]!=symmetric[(40-y)*41+x]||symmetric[y*41+x]!=symmetric[y*41+40-x])throw new AssertionError("Ultra symmetry");
  System.out.println("OK: neutral, intensity zero, preset, alpha, single pixel, NV21, reference sky transitions and slider ranges");
 }
}

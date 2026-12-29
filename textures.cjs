// Original pixel patterns for the item sprite and the 128x128 cuboid UV atlas.
// Optional rebuild: node textures.cjs
const fs = require("node:fs"), zlib = require("node:zlib");
const base = "src/main/resources/assets/cartobag/textures/";
const colors = ["00000000","41242aff","663528ff","81432bff","9b572eff","af6d38ff",
 "c38549ff","d69a59ff","e7af6aff","f2c37eff","ffda98ff","78411eff","b47117ff",
 "e9a92cff","ffdb59ff","ffffaeff"];
const ink=colors.map(c=>Buffer.from(c,'hex'));
function num(n) {const b=Buffer.alloc(4); b.writeUInt32BE(n>>>0);return b}
function chunk(name,data){
 const b=Buffer.concat([Buffer.from(name),data]);let n=-1;
 for(let v of b){n^=v;for(let i=0;i<8;i++)n=(n>>>1)^((n&1)?0xedb88320:0)}
 return Buffer.concat([num(data.length),b,num(~n)])
}
function sheet(w,h) {
 const pix=Buffer.alloc((4*w+1)*h);
 function box(x,y,a,b,c) {for(let j=0;j<b;j++)for(let i=0;i<a;i++){
  if(x+i>=w||y+j>=h||x+i<0||y+j<0)throw Error("bounds");
  ink[typeof c==="function"? c(i,j):c].copy(pix,(y+j)*(4*w+1)+1+(x+i)*4)
 }}
 function save(name) {
  const file=base+name+".png";fs.mkdirSync(require("node:path").dirname(file),{recursive:true});
  fs.writeFileSync(file,Buffer.concat([Buffer.from("89504e470d0a1a0a","hex"),
  chunk('IHDR',Buffer.concat([num(w),num(h),Buffer.from([8,6,0,0,0])])),
  chunk('IDAT',zlib.deflateSync(pix)),chunk('IEND',Buffer.alloc(0))]))
 }
 return {box,save}
}
// A 2 by 2 block of atlas texels is one leather pixel. Keep the grain in
// clusters, with a few ivory ties at the joins between hides.
const atlas=sheet(128,128), r=atlas.box;
sheet(64,32).save("entity/equipment/humanoid/cartographer_bag");



// The field atlas. The reverse carries a four-point brass compass, the front a coastline.
ink.push(...["f5deac","fff0bf","c99c62","a47143","74aba5","4d8889","859657","496846","c45236","49352a"].map(c=>Buffer.from(c+"ff","hex")));
const folio=sheet(128,80), mark=folio.box;
mark(0,0,98,33,19);
for(const x0 of [1,50]){
 mark(x0,1,48,32,18);
 mark(x0+1,2,46,30,16);
 mark(x0+2,3,44,28,19);
 mark(x0+3,4,42,26,(i,j)=>(i*23+j*83)%21==0?17:i%14==0?18:16);
 for(let i=0;i<4;i++)mark(x0+(i%2?42:2),i<2?3:26,4,4,13);
}
mark(54,5,40,24,(i,j)=>{
 const d=i+Math.sin(j*0.48)*4+j*0.36+Math.cos(i+j)*1.1;
 return d<17?21:d<20?20:d<22?17:d<29?22:(i*57+j*17)%7<2?23:22;
});
for(let j=-10;j<=10;j++)for(let i=-10;i<=10;i++){
 const d=i*i+j*j;
 if(d>=58&&d<78)mark(25+i,17+j,1,1,19);
 if(3*Math.min(Math.abs(i),Math.abs(j))+Math.max(Math.abs(i),Math.abs(j))<=10)
    mark(25+i,17+j,1,1,j<0&&Math.abs(j)>=Math.abs(i)?24:i+j<0?19:25);
}
mark(24,16,3,3,13);mark(25,17,1,1,17);
mark(0,34,24,37,(i,j)=>j<5||j>34?11:i%3==0?18:17);
folio.save("entity/folio");

// The held model needs a tiny, baked version of the Nether frame. Keep the
// decorative compass and the chart untouched inside the three-pixel binding.
{
 const palette=ink.length;
 ink.push(...["21161b","392922","533c32","745545","957059",
   "301927","5c182a","ad2434","dc5559","b35a71",
   "231a33","16404a","14736e","31aa9e","50d1b7"].map(c=>Buffer.from(c+"ff","hex")));
 for(const x0 of [1,50]){
   for(const y of [1,30])mark(x0,y,48,3,(i,j)=>{
     const grain=(i*13+(i>>1)*17+j*5+y)%11;
     return palette+(j===1?1+grain%4:((y===1)===(j===0)?2+grain%2:0));
   });
 }
 for(const side of [0,1]){
   const stem=palette+(side===0?5:10);
   mark(side*12,34,12,37,(i,j)=>{
     if(j===4||j===35)return i%3===1?14:12;
     if(j<4||j>35)return stem+(i%3===1?4:1);
     const line=(i+Math.floor(j/4)+Math.floor((j+1)/7))%4;
     return stem+(line===0?(j%5===0?3:2):line===1?1:0);
   });
 }
 folio.save("entity/folio_nether");
}

// A pale rim with small Ender inlays and fluted purpur spools on the held chart.
{
 const start=ink.length;
 ink.push(...["21162e","4e2b6a","774c86","a073a5","ca9aca","f1c8e9",
              "abac76","dcdf9c","f7f3b8","157773","40c7ae","b8ffe3"].map(c=>Buffer.from(c+"ff","hex")));
 for(const x0 of [1,50]){
   for(const y of [1,30]){
     mark(x0,y,48,3,(i,j)=>{
       const d=Math.abs((i%12)-6);
       if(d===0)return start+(j===1?11:9);
       if(d===1)return start+(j===1?10:0);
       if(j===1)return start+6+(i*7+(i>>2))%3;
       return start+((y===1)===(j===0)?2:0);
     });
   }
 }
 for(const side of [0,1]){
   mark(side*12,34,12,37,(i,j)=>{
     if(j===4||j===35)return start+(i%3===1?11:9);
     if(j<4||j>35)return start+(i%3===1?4:1);
     return start+(j%9===0?2:[2,5,3][i%3]);
   });
 }
 folio.save("entity/folio_end");
 ink.length=start;
}

// Gold lacquer, steel ferrule, coral eraser and exposed graphite.
ink.push(...["19202c","879398","d8e5de","f3f7e7","ff9281","c24c46"].map(c=>Buffer.from(c+"ff","hex")));
const pencil=sheet(16,16);
for(let y=0;y<16;y++)for(let x=0;x<16;x++){
 const u=x-y, v=x+y-15, edge=Math.abs(v);
 if(u< -13||u>13||edge>3||u<edge*2-13||u>14-edge)continue;
 let c=edge===3||u< -10||u===edge*2-13||u>=13-edge?26:
   u>=9?(v<=0?30:31):u>=6?(v<0?29:v===0?28:27):
   u<-6?(v<=0?17:9):v<0?14:v===0?13:12;
 pencil.box(x,y,1,1,c);
}
pencil.save("item/cartographer_pencil");
r(0,80,12,17,(i,j)=>[12,14,13][i%3]);
r(14,80,13,6,(i,j)=>j===4?27:[27,29,28][i%3]);
r(28,80,12,5,i=>i%3===0?31:30);
r(42,80,12,4,i=>i%3===0?9:16);
r(56,80,8,4,i=>i%2===0?9:17);
r(66,80,4,3,26);
const hide=ink.length;
ink.push(...[
 "00000000","402a29ff","654034ff","81523fff", // transparent, outline, shadows
 "a76a3bff","c98a45ff","e4a95dff","f0c486ff", // russet and saddle tan
 "ffdb9fff","ffe9b8ff","fff2cfff","d6ad7aff", // sand, cream, thread, taupe
 "bb825cff","eca848ff","ffce64ff","fff4acff"  // darker taupe and brass
].map(c=>Buffer.from(c,"hex")));
function motif(box,x,y,unit,rows){
 const w=rows[0].length;
 rows.forEach((row,j)=>{
  if(row.length!==w||/[^0-9a-f]/.test(row))throw Error("Bad leather pattern: "+row);
  for(let i=0;i<w;i++)box(x+unit*i,y+unit*j,unit,unit,hide+parseInt(row[i],16));
 });
}
r(0,0,56,36,hide+4);
r(8,0,20,8,hide+6);
for(const x of [8,36])motif(r,x,8,2,[
 "5555555555",
 "5555555555",
 "5555555555",
 "5555555555",
 "4443333444",
 "7776666555",
 "9888874bbb",
 "88888aabbb",
 "8888884bbc",
 "8877774bbb",
 "65a655abbb",
 "6656654bcb",
 "565665accb",
 "4444443ccc"
]);
for(const x of [0,28])motif(r,x,8,2,[
 "4444","4444","4444","4444","3333","4554","5665",
 "5665","5565","5665","5655","5555","4554","3443"
]);
// Short folded flap, with a broad highlight along the fold.
r(0,36,64,20,hide+4);
r(10,36,22,10,hide+7);
for(const x of [10,42])motif(r,x,46,2,[
 "77788777776",
 "67777666665",
 "66666666565",
 "56665555555",
 "44444444443"
]);
for(const x of [0,32])motif(r,x,46,2,["66666","55555","55545","55445","34443"]);
r(0,58,12,8,hide+3);
for(const x of [2,8])motif(r,x,60,1,["4554","4fe4","4ed4","4444","4334","3333"]);
r(16,58,16,7,hide+4);
r(16,62,16,2,hide+13);
r(80,36,16,7,hide+13);
for(const x of [81,89])motif(r,x,37,1,["eeeeeee","e44444d","e56665d","e56665d","e44444d","ddddddd"]);
r(104,0,16,76,hide+4);
for(const x of [105,111]){
 r(x,0,5,76,hide+5);r(x+1,0,3,76,hide+6);
}
for(const x of [72,92]){
 const depth=x===72?4:5;
 r(x,80,2*(5+depth),depth+3,hide+3);
 r(x,80+depth,2*(5+depth),2,hide+5);
}
// Charcoal skull embroidered on oxblood felt. Share the 8x8 design between
// the wearable patch and the larger, stitched inventory badge.
const thread = ink.length;
ink.push(...["29171d","63232a","a23a2b","e47238","ffca7a","14131c","333340","535463","868692","080912"]
 .map(c=>Buffer.from(c+"ff","hex")));
const skull=[
 "12555521",
 "15888751",
 "15776751",
 "19966991",
 "19966991",
 "15699651",
 "21577512",
 "12599521"
];
function badge(draw,x,y){
 draw(x,y,8,8,(i,j)=>thread+Number(skull[j][i]));
}
r(0,104,18,9,thread);
badge(r,1,105);
badge(r,10,105);
const patch=sheet(16,16);
for(let y=0;y<16;y++)for(let x=0;x<16;x++){
 const a=Math.min(x,15-x), b=Math.min(y,15-y);
 const rim=Math.min(a-1,b-1,a+b-4);
 if(rim<0)continue;
 const c=rim===0?0:rim===1?((x+y)%3===0?4:y<8?3:2):y<7?2:1;
 patch.box(x,y,1,1,thread+c);
}
badge(patch.box,4,4);
patch.save("item/nether_patch");
// Violet embroidery, pale end-stone thread and a vertical pupil.
const violet=ink.length;
ink.push(...["140f24","342049","653382","a85cce","eaacfa",
 "ede699","a7d488","36bea0","14727a","edfff2"].map(c=>Buffer.from(c+"ff","hex")));
const eye=[
 "12333321",
 "13566531",
 "25799752",
 "36800863",
 "36800863",
 "25788752",
 "13655631",
 "12333321"
];
function eyePatch(draw,x,y){
 draw(x,y,8,8,(i,j)=>violet+Number(eye[j][i]));
}
r(20,104,18,9,violet);
eyePatch(r,21,105);
eyePatch(r,30,105);
const endPatch=sheet(16,16);
for(let y=0;y<16;y++)for(let x=0;x<16;x++){
 const a=Math.min(x,15-x), b=Math.min(y,15-y);
 const rim=Math.min(a-1,b-1,a+b-4);
 if(rim<0)continue;
 const c=rim===0?0:rim===1?((x+y)%3===0?4:y<8?3:2):1;
 endPatch.box(x,y,1,1,violet+c);
}
eyePatch(endPatch.box,4,4);
endPatch.save("item/end_patch");
// Layered ivory sheets. One clean, folded corner on each exposed face.
const paper=ink.length;
ink.push(...["00000000","453445ff","736775ff","a29a9aff","cbc6baff","ece6ceff","fff8e1ff","ffffffff",
             "71352aff","b55331ff","e68b45ff","ffcd74ff"].map(c=>Buffer.from(c,"hex")));
for(let layer=0;layer<3;layer++){
 const u=42+layer*28,height=7+layer*2;
 r(u,104,26,height+1,paper+3);
 r(u+1,104,12,1,paper+7);
 for(const start of [u+1,u+14])r(start,105,12,height,(x,y)=>{
  const corner=(layer===1?x:11-x)+y;
  const tint=corner<2?4:corner===2?7:y===0?7:x===0?4:
      y>=height-3?3:y>=height-4?4:x===11?5:(layer===1?5:6);
  return paper+tint;
 });
}
// Crimson swallowtail with a brass four-point star, shared by the model and item.
const silk=ink.length;
ink.push(...["551d2c","932038","cb3341","f96453"].map(c=>Buffer.from(c+"ff","hex")));
function pennant(i,j){
 const d=Math.abs(j-3);
 if(i>6+d)return 0;
 if(i===6+d||j===6)return silk;
 if(j===0)return silk+3;
 if(i===0)return j===1||j===5?14:silk+1;
 if(i===3 && d<=2||j===3 && Math.abs(i-3)<=1)return d===0&&i===3?15:14;
 return silk+(i>=6||j===5?1:2);
}
r(60,0,4,19,(i,j)=>j===9||j===15?12:i%2===1?6:3);
r(65,0,8,4,(i,j)=>j<2?15:j===2?14:12);
r(74,0,22,8,0);
r(75,0,10,1,silk+3);r(85,0,10,1,silk);
r(74,1,1,7,silk);r(75,1,10,7,pennant);
r(86,1,10,7,(i,j)=>pennant(9-i,j));
const signal=sheet(16,16);
signal.box(2,1,3,15,1);signal.box(3,2,1,13,7);
signal.box(2,0,3,3,11);signal.box(2,0,2,2,14);signal.box(2,0,1,1,15);
signal.box(5,2,10,7,(i,j)=>j===0?silk:pennant(i,j));
signal.box(5,3,7,1,silk+3);
signal.box(2,3,3,1,12);signal.box(2,7,3,1,12);
signal.save("item/cartographer_flag");
// An eight-pixel gauge on the flap. The needle and the stitched rim advance together.
{
 const base=ink.length;
 const shades=["201c26","40323b","312735","625148","fff0cb","ff9956","d4ddea","9ee574","51dfcc","77baff","d898ff","ffcf57"];
 ink.push(...shades.map(c=>Buffer.from(c+"ff","hex")));
 const faces=[
   "00111100",
   "01666610",
   "16244261",
   "16222261",
   "16222261",
   "16244261",
   "01611610",
   "00111100"
 ];
 const pointers=[[[2,4],[1,4]],[[2,3],[1,2]],[[3,3],[3,2]],
                 [[4,3],[4,2]],[[5,3],[6,2]],[[5,4],[6,4]]];
 for(let level=0;level<6;level++){
   const u=level*18;
   r(u,118,18,9,base);
   for(const ox of [u+1,u+10]){
     r(ox,119,8,8,(i,j)=>{
       let c=Number(faces[j][i]);
       return base+(c===6?6+level:c);
     });
     for(const [x,y] of pointers[level])r(ox+x,119+y,1,1,base+5);
     r(ox+3,123,2,1,base+4);
   }
 }
 // Inventory sprite: bronze bezel, ivory ticks, a vermilion hand and a mechanical counter.
 const gauge=sheet(16,16);
 const design=[
   "................",
   "....00000000....",
   "..003334433300..",
   "..034666666530..",
   ".03462244226530.",
   ".03624222242630.",
   ".04622222522630.",
   ".04642225524630.",
   ".03622245222630.",
   ".03622222222630.",
   ".03560000006530.",
   ".00360464606300.",
   "..036000000630..",
   "..003333333300..",
   "....00000000....",
   "................"
 ];
 design.forEach((row,y)=>[...row].forEach((v,x)=>{
   if(v!==".")gauge.box(x,y,1,1,base+(v==="6"?11:Number(v)));
 }));
 gauge.save("item/odometer_patch");
}
atlas.save("entity/cartographer_bag");

// Stacked page edges and a russet tie distinguish this upgrade from loose paper.
const bundle=sheet(16,16);
const bundleRows=[
 "0000000000000000",
 "0000000001111000",
 "0000001116776100",
 "0001116766665100",
 "0117766666655110",
 "0166666665551410",
 "0156666651111610",
 "0188851115441810",
 "019aa8888888a910",
 "0189999bb9998810",
 "0141188aa8881510",
 "0155411881454100",
 "0011455111511000",
 "0000114551100000",
 "0000001110000000",
 "0000000000000000"];
bundle.box(0,0,16,16,(i,j)=>paper+parseInt(bundleRows[j][i],16));
bundle.save("item/paper_stack");

// The same silhouette at native inventory resolution.
const icon=sheet(16,16);
motif(icon.box,0,0,1,[
 "0000001111000000",
 "0000017654100000",
 "0000174115410000",
 "0001e31001351000",
 "0001540000141000",
 "0011111111111100",
 "0017988887775100",
 "0016777666654100",
 "0015666fe5554100",
 "0014444ed4443100",
 "0001988447bb3100",
 "000188887abb3100",
 "000176a664cb3100",
 "0001656654bc3100",
 "0001455543cc2100",
 "0000111111111000"
]);
icon.save("item/cartographer_bag");
